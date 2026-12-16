package org.rutebanken.tiamat.externalapis.gbfs;

import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.entur.gbfs.validation.model.FileValidationError;
import org.rutebanken.tiamat.model.job.AnalyzeImportErrorType;
import org.rutebanken.tiamat.model.job.ImportWarnings;
import org.rutebanken.tiamat.model.job.JobError;

import java.io.IOException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Extracts the field errors from the errors of the GBFS validator, which reports one error per field:
 * <ul>
 * <li>missing required field: "#/data/stations/1: required key [lat] not found"</li>
 * <li>field which is not a number: "#/data/stations/1/lon: expected type: Number, found: String" (or Integer)</li>
 * </ul>
 * The coordinates of the stations are checked by {@link #findInvalidStationCoordinates}: the validator only reports
 * the values out of range, and accepts (0, 0).
 * <p>
 * The errors on an optional field of the GBFS specification (ex: email, phone_number, rental_uris, rental_apps), or
 * inside it, are set apart as {@link OptionalFieldError}: they must not cancel the import. The invalid values can be
 * removed from the file with {@link #removeInvalidOptionalValues}, so that they are not imported.
 */
public final class GbfsFieldErrorExtractor {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern REQUIRED_KEY_NOT_FOUND = Pattern.compile("^(#[^:]*): required key \\[([^\\]]+)] not found$");
    private static final Pattern NUMBER_EXPECTED = Pattern.compile("^(#[^:]*): expected type: (Number|Integer), found: .*$");
    private static final Pattern INDEX = Pattern.compile("\\d+");
    private static final Pattern OUT_OF_RANGE = Pattern.compile("^(#[^:]*): \\S+ is not (less|greater) or equal to \\S+$");
    private static final Pattern STATION_COORDINATE = Pattern.compile("^#/data/stations/\\d+/(lat|lon)$");
    private static final Pattern ERROR_PATH = Pattern.compile("^(#[^:]*):");

    /**
     * List name in "data" -> kind of object and name of its id field
     */
    private static final Map<String, Entity> ENTITIES = Map.of(
            "stations", new Entity("station", "station_id"),
            "vehicle_types", new Entity("vehicle_type", "vehicle_type_id"),
            "plans", new Entity("plan", "plan_id")
    );

    /**
     * Optional fields of the objects of the lists in "data" (GBFS 2.x and 3.0), by list name. Only the fields that
     * Tiamat can import without are listed: an error on one of them, or inside it, does not cancel the import.
     */
    private static final Map<String, Set<String>> OPTIONAL_ENTITY_FIELDS = Map.of(
            "stations", Set.of("short_name", "address", "cross_street", "city", "region_id", "post_code",
                    "station_opening_hours", "rental_methods", "is_virtual_station", "station_area", "parking_type",
                    "parking_hoop", "contact_phone", "capacity", "vehicle_capacity", "vehicle_type_capacity",
                    "vehicle_types_capacity", "vehicle_type_area_capacity", "vehicle_docks_capacity", "is_valet_station",
                    "is_charging_station", "rental_uris"),
            "vehicle_types", Set.of("name", "wheel_count", "max_permitted_speed", "rated_power", "default_reserve_time",
                    "return_constraint", "vehicle_assets", "default_pricing_plan_id", "pricing_plan_ids",
                    "cargo_volume_capacity", "cargo_load_capacity", "rider_capacity", "make", "model", "color",
                    "description", "vehicle_accessories", "g_CO2_km", "vehicle_image")
    );

    /**
     * Optional fields of "data", by file. feed_contact_email and opening_hours are not listed: they are required in
     * GBFS 3.0.
     */
    private static final Map<String, Set<String>> OPTIONAL_DATA_FIELDS = Map.of(
            "system_information.json", Set.of("short_name", "operator", "url", "purchase_url", "start_date",
                    "phone_number", "email", "license_id", "license_url", "attribution_organization_name",
                    "attribution_url", "brand_assets", "terms_url", "terms_last_updated", "privacy_url",
                    "privacy_last_updated", "rental_apps")
    );

    /**
     * max_range_meters is only required when propulsion_type is not human: when propulsion_type is missing, the
     * validator also reports max_range_meters as missing.
     */
    private static final String PROPULSION_TYPE = "propulsion_type";
    private static final String MAX_RANGE_METERS = "max_range_meters";

    private GbfsFieldErrorExtractor() {
    }

    /**
     * @param fieldErrors         the field errors
     * @param otherErrors         the other errors of the validator (wrong value, wrong format…)
     * @param optionalFieldErrors the errors on an optional field, or inside it, whatever their kind
     */
    public record Result(List<GbfsFieldError> fieldErrors, List<FileValidationError> otherErrors,
                         List<OptionalFieldError> optionalFieldErrors) {
    }

    /**
     * @param fieldError   the field in error
     * @param valuePointer JSON pointer of the value to remove so that it is not imported (the invalid value, or the
     *                     incomplete object inside the optional field), null when there is nothing to remove (ex: the
     *                     optional field itself is missing)
     */
    public record OptionalFieldError(GbfsFieldError fieldError, String valuePointer) {
    }

    private record Entity(String name, String idField) {
    }

    /**
     * @param file      name of the file (ex: station_information.json)
     * @param errors    errors reported by the GBFS validator on this file
     * @param fileBytes content of the file, to find the id of the objects holding the fields in error
     */
    public static Result extract(String file, List<FileValidationError> errors, byte[] fileBytes) {
        JsonNode root = readTree(fileBytes);
        List<GbfsFieldError> fieldErrors = new ArrayList<>();
        List<FileValidationError> otherErrors = new ArrayList<>();
        List<OptionalFieldError> optionalFieldErrors = new ArrayList<>();
        for (FileValidationError error : errors) {
            String message = error.message() != null ? error.message() : "";
            Matcher missing = REQUIRED_KEY_NOT_FOUND.matcher(message);
            Matcher notANumber = NUMBER_EXPECTED.matcher(message);
            OptionalFieldError optionalFieldError = toOptionalFieldError(file, message, missing, notANumber, root);
            if (optionalFieldError != null) {
                optionalFieldErrors.add(optionalFieldError);
            } else if (missing.matches()) {
                fieldErrors.add(toFieldError(file, GbfsFieldError.Kind.MISSING, pathSegments(missing.group(1)), missing.group(2), root));
            } else if (notANumber.matches()) {
                List<String> segments = pathSegments(notANumber.group(1));
                GbfsFieldError.Kind kind = "Integer".equals(notANumber.group(2))
                        ? GbfsFieldError.Kind.INVALID_INTEGER
                        : GbfsFieldError.Kind.INVALID_NUMBER;
                fieldErrors.add(toFieldError(file, kind, segments.subList(0, segments.size() - 1), segments.getLast(), root));
            } else if (!isStationCoordinateOutOfRange(message)) {
                // the station coordinates out of range are reported by findInvalidStationCoordinates, with the coordinates of the station
                otherErrors.add(error);
            }
        }
        fieldErrors.removeIf(fieldError -> isMaxRangeMetersOfAVehicleTypeWithoutPropulsionType(fieldError, fieldErrors));
        return new Result(fieldErrors, otherErrors, optionalFieldErrors);
    }

    /**
     * @param fileBytes content of the file
     * @param errors    the errors on optional fields of this file, see {@link Result#optionalFieldErrors()}
     */
    public static byte[] removeInvalidOptionalValues(byte[] fileBytes, List<OptionalFieldError> errors) {
        List<String> pointers = errors.stream()
                .map(OptionalFieldError::valuePointer)
                .filter(Objects::nonNull)
                .distinct()
                // the last items of a list first, so that removing an item does not shift the next ones
                .sorted(Comparator.comparing(GbfsFieldErrorExtractor::pointerSegments, GbfsFieldErrorExtractor::compareSegments).reversed())
                .toList();
        JsonNode root = readTree(fileBytes);
        if (pointers.isEmpty() || root == null) {
            return fileBytes;
        }
        for (String pointer : pointers) {
            JsonPointer jsonPointer = JsonPointer.compile(pointer);
            JsonNode parent = root.at(jsonPointer.head());
            String last = jsonPointer.last().getMatchingProperty();
            if (parent instanceof ObjectNode object) {
                object.remove(last);
            } else if (parent instanceof ArrayNode array && INDEX.matcher(last).matches()) {
                array.remove(Integer.parseInt(last));
            }
        }
        try {
            return MAPPER.writeValueAsBytes(root);
        } catch (IOException e) {
            return fileBytes;
        }
    }

    public static byte[] convertTextualStationCoordinates(byte[] fileBytes) {
        JsonNode root = readTree(fileBytes);
        JsonNode stations = root != null ? root.path("data").path("stations") : null;
        if (stations == null || !stations.isArray()) {
            return fileBytes;
        }
        boolean changed = false;
        for (int index = 0; index < stations.size(); index++) {
            if (!(stations.get(index) instanceof ObjectNode object)) {
                continue;
            }
            for (String field : List.of("lat", "lon")) {
                JsonNode value = object.get(field);
                if (value != null && value.isTextual()) {
                    try {
                        object.put(field, Double.parseDouble(value.asText().trim()));
                        changed = true;
                        JobError warning = JobError.warning(AnalyzeImportErrorType.INVALID_FORMAT_NUMBER)
                                .withParam("file", "station_information.json")
                                .withParam("entity", "station");
                        // the station_id may be missing: it is then reported by the validation, use the position
                        String stationId = findEntityId(stations, index, "station_id");
                        if (stationId != null) {
                            warning.withParam("entityId", stationId);
                        } else {
                            warning.withParam("position", String.valueOf(index + 1));
                        }
                        ImportWarnings.add(warning
                                .withParam("field", field)
                                .withParam("expected", "number"));
                    } catch (NumberFormatException e) {
                        // not a number: kept as a string, reported by the validator
                    }
                }
            }
        }
        if (!changed) {
            return fileBytes;
        }
        try {
            return MAPPER.writeValueAsBytes(root);
        } catch (JsonProcessingException e) {
            return fileBytes;
        }
    }

    public static byte[] convertIntegerStationIds(byte[] fileBytes) {
        JsonNode root = readTree(fileBytes);
        JsonNode stations = root != null ? root.path("data").path("stations") : null;
        if (stations == null || !stations.isArray()) {
            return fileBytes;
        }
        boolean changed = false;
        for (JsonNode station : stations) {
            if (!(station instanceof ObjectNode object)) {
                continue;
            }
            JsonNode id = object.get("station_id");
            if (id != null && id.isIntegralNumber()) {
                object.put("station_id", id.asText());
                changed = true;
                ImportWarnings.add(JobError.warning(AnalyzeImportErrorType.INVALID_FORMAT_ID)
                        .withParam("file", "station_information.json")
                        .withParam("entity", "station")
                        .withParam("entityId", id.asText())
                        .withParam("field", "station_id")
                        .withParam("expected", "string"));
            }
        }
        if (!changed) {
            return fileBytes;
        }
        try {
            return MAPPER.writeValueAsBytes(root);
        } catch (JsonProcessingException e) {
            return fileBytes;
        }
    }

    /**
     * @return the error on an optional field or inside it, null when the error is not on an optional field
     */
    private static OptionalFieldError toOptionalFieldError(String file, String message, Matcher missing, Matcher notANumber,
                                                           JsonNode root) {
        Matcher errorPath = ERROR_PATH.matcher(message);
        if (!errorPath.find()) {
            return null;
        }
        // path of the value in error, or of the object without the missing key
        List<String> violation = pathSegments(errorPath.group(1));
        String missingKey = missing.matches() ? missing.group(2) : null;
        List<String> fieldPath = missingKey != null
                ? Stream.concat(violation.stream(), Stream.of(missingKey)).toList()
                : violation;
        if (fieldPath.isEmpty() || !"data".equals(fieldPath.get(0))) {
            return null;
        }

        // depth of the object holding the optional field: an object of a list in "data", or "data" itself
        boolean inEntity = fieldPath.size() >= 4 && ENTITIES.containsKey(fieldPath.get(1)) && INDEX.matcher(fieldPath.get(2)).matches();
        int objectDepth = inEntity ? 3 : 1;
        Set<String> optionalFields = inEntity
                ? OPTIONAL_ENTITY_FIELDS.getOrDefault(fieldPath.get(1), Set.of())
                : OPTIONAL_DATA_FIELDS.getOrDefault(file, Set.of());
        if (fieldPath.size() <= objectDepth || !optionalFields.contains(fieldPath.get(objectDepth))) {
            return null;
        }

        GbfsFieldError.Kind kind;
        if (missingKey != null) {
            kind = GbfsFieldError.Kind.MISSING;
        } else if (notANumber.matches()) {
            kind = "Integer".equals(notANumber.group(2)) ? GbfsFieldError.Kind.INVALID_INTEGER : GbfsFieldError.Kind.INVALID_NUMBER;
        } else {
            kind = GbfsFieldError.Kind.INVALID;
        }
        // an invalid value is removed; an object without a required key is removed when it is inside the optional
        // field (ex: rental_apps.android), not when it is the optional field itself (ex: rental_apps without ios).
        // A value deeper inside the optional field is removed with its enclosing element (ex: the whole
        // vehicle_types_capacity item whose count is invalid), so that no incomplete element is imported.
        String valuePointer = missingKey == null || violation.size() > objectDepth + 1
                ? "/" + String.join("/", violation.subList(0, Math.min(violation.size(), objectDepth + 2)))
                : null;
        String value = null;
        if (kind == GbfsFieldError.Kind.INVALID && root != null) {
            JsonNode node = root.at("/" + String.join("/", violation));
            value = node.isValueNode() ? node.asText() : null;
        }
        String field = String.join(".", withoutIndexes(fieldPath.subList(objectDepth, fieldPath.size())));

        if (!inEntity) {
            return new OptionalFieldError(new GbfsFieldError(file, kind, null, null, null, field, value), valuePointer);
        }
        Entity entity = ENTITIES.get(fieldPath.get(1));
        int index = Integer.parseInt(fieldPath.get(2));
        return new OptionalFieldError(new GbfsFieldError(file, kind, entity.name(),
                findEntityId(root, fieldPath.get(1), index, entity.idField()), index + 1, field, value), valuePointer);
    }

    private static List<String> pointerSegments(String pointer) {
        return Arrays.stream(pointer.split("/")).filter(segment -> !segment.isEmpty()).toList();
    }

    /**
     * Compares the segments of two paths one by one, the indexes as numbers; a path is before the paths it contains
     */
    private static int compareSegments(List<String> a, List<String> b) {
        for (int i = 0; i < Math.min(a.size(), b.size()); i++) {
            String x = a.get(i);
            String y = b.get(i);
            int comparison = INDEX.matcher(x).matches() && INDEX.matcher(y).matches()
                    ? Long.compare(Long.parseLong(x), Long.parseLong(y))
                    : x.compareTo(y);
            if (comparison != 0) {
                return comparison;
            }
        }
        return Integer.compare(a.size(), b.size());
    }

    /**
     * Finds the stations whose coordinates are invalid: (0, 0), latitude out of [-90, 90] or longitude out of
     * [-180, 180]. The stations whose lat or lon is missing or is not a number are ignored: they are reported by
     * {@link #extract}.
     *
     * @param file      name of the file (station_information.json)
     * @param fileBytes content of the file
     * @return one INVALID_COORDINATES error per station, whose value is "lat, lon" as written in the file
     */
    public static List<GbfsFieldError> findInvalidStationCoordinates(String file, byte[] fileBytes) {
        JsonNode root = readTree(fileBytes);
        JsonNode stations = root != null ? root.path("data").path("stations") : null;
        List<GbfsFieldError> errors = new ArrayList<>();
        if (stations == null || !stations.isArray()) {
            return errors;
        }
        for (int index = 0; index < stations.size(); index++) {
            JsonNode station = stations.get(index);
            JsonNode lat = station.path("lat");
            JsonNode lon = station.path("lon");
            if (!lat.isNumber() || !lon.isNumber()) {
                continue;
            }
            double latitude = lat.doubleValue();
            double longitude = lon.doubleValue();
            boolean nullIsland = latitude == 0 && longitude == 0;
            boolean outOfRange = Math.abs(latitude) > 90 || Math.abs(longitude) > 180;
            if (nullIsland || outOfRange) {
                errors.add(new GbfsFieldError(file, GbfsFieldError.Kind.INVALID_COORDINATES, "station",
                        findEntityId(stations, index, "station_id"), index + 1, "lat, lon", lat.asText() + ", " + lon.asText()));
            }
        }
        return errors;
    }

    private static boolean isStationCoordinateOutOfRange(String message) {
        Matcher matcher = OUT_OF_RANGE.matcher(message);
        return matcher.matches() && STATION_COORDINATE.matcher(matcher.group(1)).matches();
    }

    private static List<String> pathSegments(String path) {
        return Arrays.stream(path.substring(1).split("/"))
                .filter(segment -> !segment.isEmpty())
                .toList();
    }

    /**
     * @param segments segments of the path of the object holding the field (ex: data, stations, 1)
     * @param key      name of the field
     */
    private static GbfsFieldError toFieldError(String file, GbfsFieldError.Kind kind, List<String> segments, String key, JsonNode root) {
        Entity entity = segments.size() >= 3 && "data".equals(segments.get(0)) && INDEX.matcher(segments.get(2)).matches()
                ? ENTITIES.get(segments.get(1))
                : null;
        if (entity == null) {
            List<String> parents = withoutIndexes(segments);
            if (!parents.isEmpty() && "data".equals(parents.get(0))) {
                parents = parents.subList(1, parents.size());
            }
            return new GbfsFieldError(file, kind, null, null, null, toField(parents, key));
        }

        int index = Integer.parseInt(segments.get(2));
        return new GbfsFieldError(file, kind, entity.name(), findEntityId(root, segments.get(1), index, entity.idField()),
                index + 1, toField(withoutIndexes(segments.subList(3, segments.size())), key));
    }

    private static List<String> withoutIndexes(List<String> segments) {
        return segments.stream().filter(segment -> !INDEX.matcher(segment).matches()).toList();
    }

    private static String toField(List<String> parents, String key) {
        return parents.isEmpty() ? key : String.join(".", parents) + "." + key;
    }

    private static String findEntityId(JsonNode root, String list, int index, String idField) {
        return root == null ? null : findEntityId(root.path("data").path(list), index, idField);
    }

    private static String findEntityId(JsonNode objects, int index, String idField) {
        JsonNode id = objects.path(index).path(idField);
        return id.isValueNode() && !id.isNull() && !id.asText().isBlank() ? id.asText() : null;
    }

    private static boolean isMaxRangeMetersOfAVehicleTypeWithoutPropulsionType(GbfsFieldError fieldError,
                                                                               List<GbfsFieldError> fieldErrors) {
        return fieldError.kind() == GbfsFieldError.Kind.MISSING
                && "vehicle_type".equals(fieldError.entity())
                && MAX_RANGE_METERS.equals(fieldError.field())
                && fieldErrors.stream().anyMatch(other -> other.kind() == GbfsFieldError.Kind.MISSING
                && "vehicle_type".equals(other.entity())
                && other.position().equals(fieldError.position())
                && PROPULSION_TYPE.equals(other.field()));
    }

    private static JsonNode readTree(byte[] fileBytes) {
        try {
            return fileBytes != null ? MAPPER.readTree(fileBytes) : null;
        } catch (IOException e) {
            return null;
        }
    }
}
