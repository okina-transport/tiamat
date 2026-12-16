package org.rutebanken.tiamat.externalapis.gbfs;

import org.entur.gbfs.validation.GbfsValidatorFactory;
import org.entur.gbfs.validation.model.FileValidationError;
import org.entur.gbfs.validation.model.ValidationResult;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.rutebanken.tiamat.externalapis.gbfs.GbfsFieldErrorExtractor.OptionalFieldError;
import org.rutebanken.tiamat.model.job.AnalyzeImportErrorType;
import org.rutebanken.tiamat.model.job.ImportWarnings;
import org.rutebanken.tiamat.model.job.JobError;

import static org.assertj.core.api.Assertions.assertThat;
import static org.rutebanken.tiamat.externalapis.gbfs.GbfsFieldError.Kind.INVALID;
import static org.rutebanken.tiamat.externalapis.gbfs.GbfsFieldError.Kind.INVALID_COORDINATES;
import static org.rutebanken.tiamat.externalapis.gbfs.GbfsFieldError.Kind.INVALID_INTEGER;
import static org.rutebanken.tiamat.externalapis.gbfs.GbfsFieldError.Kind.INVALID_NUMBER;
import static org.rutebanken.tiamat.externalapis.gbfs.GbfsFieldError.Kind.MISSING;

/**
 * Runs the real GBFS validator, then checks the missing required fields extracted from its errors.
 */
class GbfsFieldErrorExtractorTest {

    private static final long NOW = Instant.now().getEpochSecond();
    private static final String NOW_ISO = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();

    @Test
    void extractsMissingFieldsOfStationsV23() {
        String stationInformation = """
                {"last_updated": %d, "ttl": 0, "version": "2.3", "data": {"stations": [
                  {"station_id": "ST1", "name": "A", "lat": 45.1, "lon": 5.7},
                  {"station_id": "42", "name": "B", "lon": 5.7},
                  {"name": "C", "lat": 45.1},
                  {"station_id": "ST4", "name": "D", "lat": 45.1, "lon": 5.7, "station_area": {"type": "MultiPolygon"}}
                ]}}
                """.formatted(NOW);

        GbfsFieldErrorExtractor.Result result = validateAndExtract("station_information", stationInformation);

        assertThat(result.fieldErrors()).containsExactlyInAnyOrder(
                new GbfsFieldError("station_information.json", MISSING, "station", "42", 2, "lat"),
                new GbfsFieldError("station_information.json", MISSING, "station", null, 3, "station_id"),
                new GbfsFieldError("station_information.json", MISSING, "station", null, 3, "lon"));
        // station_area is optional: the incomplete station_area is only a warning, and is not removed
        assertThat(result.optionalFieldErrors()).containsExactly(new OptionalFieldError(
                new GbfsFieldError("station_information.json", MISSING, "station", "ST4", 4, "station_area.coordinates"), null));
        assertThat(result.otherErrors()).isEmpty();
    }

    @Test
    void extractsMissingFieldsOfStationsV30() {
        String stationInformation = """
                {"last_updated": "%s", "ttl": 0, "version": "3.0", "data": {"stations": [
                  {"station_id": "42", "name": [{"text": "B"}], "lon": 5.7},
                  {"station_id": "43", "name": [{"text": "C", "language": "fr"}], "lat": 45.1, "lon": 5.7,
                   "vehicle_types_capacity": [{"vehicle_type_ids": ["bike"]}]}
                ]}}
                """.formatted(NOW_ISO);

        GbfsFieldErrorExtractor.Result result = validateAndExtract("station_information", stationInformation);

        assertThat(result.fieldErrors()).containsExactlyInAnyOrder(
                new GbfsFieldError("station_information.json", MISSING, "station", "42", 1, "lat"),
                new GbfsFieldError("station_information.json", MISSING, "station", "42", 1, "name.language"));
        // the incomplete vehicle_types_capacity item is removed
        assertThat(result.optionalFieldErrors()).containsExactly(new OptionalFieldError(
                new GbfsFieldError("station_information.json", MISSING, "station", "43", 2, "vehicle_types_capacity.count"),
                "/data/stations/1/vehicle_types_capacity/0"));
    }

    @Test
    void extractsMissingFieldsOutsideOfAListOfObjects() {
        String systemInformation = """
                {"last_updated": %d, "ttl": 0, "version": "2.3", "data": {"system_id": "s", "language": "fr", "name": "n"}}
                """.formatted(NOW);

        GbfsFieldErrorExtractor.Result result = validateAndExtract("system_information", systemInformation);

        assertThat(result.fieldErrors()).containsExactly(
                new GbfsFieldError("system_information.json", MISSING, null, null, null, "timezone"));
    }

    @Test
    void doesNotReportMaxRangeMetersWhenPropulsionTypeIsMissing() {
        String vehicleTypes = """
                {"last_updated": %d, "ttl": 0, "version": "2.3", "data": {"vehicle_types": [
                  {"vehicle_type_id": "ebike", "form_factor": "bicycle", "propulsion_type": "electric_assist"},
                  {"vehicle_type_id": "bike", "form_factor": "bicycle"}
                ]}}
                """.formatted(NOW);

        GbfsFieldErrorExtractor.Result result = validateAndExtract("vehicle_types", vehicleTypes);

        assertThat(result.fieldErrors()).containsExactlyInAnyOrder(
                new GbfsFieldError("vehicle_types.json", MISSING, "vehicle_type", "ebike", 1, "max_range_meters"),
                new GbfsFieldError("vehicle_types.json", MISSING, "vehicle_type", "bike", 2, "propulsion_type"));
    }

    @Test
    void keepsTheOtherErrorsApart() {
        String stationInformation = """
                {"last_updated": %d, "ttl": 0, "version": "2.3", "data": {"stations": [
                  {"station_id": "42", "name": 12, "lat": 45.1, "lon": 5.7}
                ]}}
                """.formatted(NOW);

        GbfsFieldErrorExtractor.Result result = validateAndExtract("station_information", stationInformation);

        assertThat(result.fieldErrors()).isEmpty();
        assertThat(result.optionalFieldErrors()).isEmpty();
        assertThat(result.otherErrors()).isNotEmpty();
    }

    @Test
    void extractsInvalidValuesOfOptionalFields() {
        String stationInformation = """
                {"last_updated": %d, "ttl": 0, "version": "2.3", "data": {"stations": [
                  {"station_id": "42", "name": "B", "lat": 45.1, "lon": 5.7, "rental_methods": ["bitcoin"]}
                ]}}
                """.formatted(NOW);

        GbfsFieldErrorExtractor.Result result = validateAndExtract("station_information", stationInformation);

        assertThat(result.fieldErrors()).isEmpty();
        assertThat(result.otherErrors()).isEmpty();
        assertThat(result.optionalFieldErrors()).containsExactly(new OptionalFieldError(
                new GbfsFieldError("station_information.json", INVALID, "station", "42", 1, "rental_methods", "bitcoin"),
                "/data/stations/0/rental_methods/0"));
    }

    @Test
    void extractsFieldsWhichAreNotNumbersV23() {
        String stationInformation = """
                {"last_updated": %d, "ttl": 0, "version": "2.3", "data": {"stations": [
                  {"station_id": "42", "name": "B", "lat": 45.1, "lon": "5,7"},
                  {"station_id": "43", "name": "C", "lat": "45.1", "lon": null, "capacity": "12"},
                  {"station_id": "44", "name": "D", "lat": true, "lon": 5.7, "capacity": 12.5,
                   "vehicle_type_capacity": {"bike": "x"}}
                ]}}
                """.formatted(NOW);

        GbfsFieldErrorExtractor.Result result = validateAndExtract("station_information", stationInformation);

        assertThat(result.fieldErrors()).containsExactlyInAnyOrder(
                new GbfsFieldError("station_information.json", INVALID_NUMBER, "station", "42", 1, "lon"),
                new GbfsFieldError("station_information.json", INVALID_NUMBER, "station", "43", 2, "lat"),
                new GbfsFieldError("station_information.json", INVALID_NUMBER, "station", "43", 2, "lon"),
                new GbfsFieldError("station_information.json", INVALID_NUMBER, "station", "44", 3, "lat"));
        // capacity and vehicle_type_capacity are optional: their invalid values are removed
        assertThat(result.optionalFieldErrors()).containsExactlyInAnyOrder(
                new OptionalFieldError(new GbfsFieldError("station_information.json", INVALID_INTEGER, "station", "43", 2, "capacity"),
                        "/data/stations/1/capacity"),
                new OptionalFieldError(new GbfsFieldError("station_information.json", INVALID_INTEGER, "station", "44", 3, "capacity"),
                        "/data/stations/2/capacity"),
                new OptionalFieldError(new GbfsFieldError("station_information.json", INVALID_NUMBER, "station", "44", 3, "vehicle_type_capacity.bike"),
                        "/data/stations/2/vehicle_type_capacity/bike"));
        assertThat(result.otherErrors()).isEmpty();
    }

    @Test
    void extractsFieldsWhichAreNotNumbersV30() {
        String stationInformation = """
                {"last_updated": "%s", "ttl": 0, "version": "3.0", "data": {"stations": [
                  {"station_id": "42", "name": [{"text": "B", "language": "fr"}], "lat": 45.1, "lon": "abc",
                   "vehicle_types_capacity": [{"vehicle_type_ids": ["bike"], "count": "3"}]}
                ]}}
                """.formatted(NOW_ISO);

        GbfsFieldErrorExtractor.Result result = validateAndExtract("station_information", stationInformation);

        assertThat(result.fieldErrors()).containsExactly(
                new GbfsFieldError("station_information.json", INVALID_NUMBER, "station", "42", 1, "lon"));
        // the whole vehicle_types_capacity item is removed, not only its count
        assertThat(result.optionalFieldErrors()).containsExactly(new OptionalFieldError(
                new GbfsFieldError("station_information.json", INVALID_INTEGER, "station", "42", 1, "vehicle_types_capacity.count"),
                "/data/stations/0/vehicle_types_capacity/0"));
    }

    @Test
    void removesTheItemsOfOptionalFieldsHoldingAnInvalidValue() throws Exception {
        String stationInformation = """
                {"last_updated": "%s", "ttl": 0, "version": "3.0", "data": {"stations": [
                  {"station_id": "42", "name": [{"text": "B", "language": "fr"}], "lat": 45.1, "lon": 5.7,
                   "vehicle_types_capacity": [{"vehicle_type_ids": ["bike"], "count": "abc"}, {"vehicle_type_ids": ["ebike"], "count": 2},
                                              {"vehicle_type_ids": ["cargo"], "count": "x"}]}
                ]}}
                """.formatted(NOW_ISO);
        byte[] bytes = stationInformation.getBytes(StandardCharsets.UTF_8);

        GbfsFieldErrorExtractor.Result result = validateAndExtract("station_information", stationInformation);
        byte[] cleaned = GbfsFieldErrorExtractor.removeInvalidOptionalValues(bytes, result.optionalFieldErrors());

        JsonNode capacities = new ObjectMapper().readTree(cleaned).at("/data/stations/0/vehicle_types_capacity");
        assertThat(capacities).hasSize(1);
        assertThat(capacities.get(0).path("vehicle_type_ids").get(0).asText()).isEqualTo("ebike");
        assertThat(capacities.get(0).path("count").asInt()).isEqualTo(2);
    }

    @Test
    void convertsTextualCoordinatesOfAStationWithoutId() throws Exception {
        String stationInformation = """
                {"last_updated": "%s", "ttl": 0, "version": "3.0", "data": {"stations": [
                  {"name": [{"text": "B", "language": "fr"}], "lat": "45.1", "lon": 5.7}
                ]}}
                """.formatted(NOW_ISO);

        ImportWarnings.start();
        byte[] converted = GbfsFieldErrorExtractor.convertTextualStationCoordinates(stationInformation.getBytes(StandardCharsets.UTF_8));
        List<JobError> warnings = ImportWarnings.stop();

        assertThat(new ObjectMapper().readTree(converted).at("/data/stations/0/lat").isNumber()).isTrue();
        assertThat(warnings).containsExactly(JobError.warning(AnalyzeImportErrorType.INVALID_FORMAT_NUMBER)
                .withParam("file", "station_information.json")
                .withParam("entity", "station")
                .withParam("position", "1")
                .withParam("field", "lat")
                .withParam("expected", "number"));
    }

    @Test
    void extractsFieldsWhichAreNotNumbersOutsideOfAListOfObjects() {
        String systemInformation = """
                {"last_updated": %d, "ttl": "60", "version": "2.3",
                 "data": {"system_id": "s", "language": "fr", "name": "n", "timezone": "Europe/Paris"}}
                """.formatted(NOW);

        GbfsFieldErrorExtractor.Result result = validateAndExtract("system_information", systemInformation);

        assertThat(result.fieldErrors()).containsExactly(
                new GbfsFieldError("system_information.json", INVALID_INTEGER, null, null, null, "ttl"));
    }

    @Test
    void findsInvalidStationCoordinatesV23() {
        String stationInformation = """
                {"last_updated": %d, "ttl": 0, "version": "2.3", "data": {"stations": [
                  {"station_id": "41", "name": "OK", "lat": 45.1, "lon": 0},
                  {"station_id": "42", "name": "A", "lat": 0, "lon": 0},
                  {"station_id": "43", "name": "B", "lat": 91.5, "lon": 5.7},
                  {"station_id": "44", "name": "C", "lat": 45.1, "lon": -181},
                  {"name": "D", "lat": 0.0, "lon": 0.0},
                  {"station_id": "46", "name": "E", "lat": "0", "lon": 0}
                ]}}
                """.formatted(NOW);
        byte[] bytes = stationInformation.getBytes(StandardCharsets.UTF_8);

        GbfsFieldErrorExtractor.Result result = validateAndExtract("station_information", stationInformation);
        List<GbfsFieldError> coordinates = GbfsFieldErrorExtractor.findInvalidStationCoordinates("station_information.json", bytes);

        // the values out of range are only reported with the coordinates of the station
        assertThat(result.fieldErrors()).containsExactlyInAnyOrder(
                new GbfsFieldError("station_information.json", MISSING, "station", null, 5, "station_id"),
                new GbfsFieldError("station_information.json", INVALID_NUMBER, "station", "46", 6, "lat"));
        assertThat(result.otherErrors()).isEmpty();
        assertThat(coordinates).containsExactly(
                new GbfsFieldError("station_information.json", INVALID_COORDINATES, "station", "42", 2, "lat, lon", "0, 0"),
                new GbfsFieldError("station_information.json", INVALID_COORDINATES, "station", "43", 3, "lat, lon", "91.5, 5.7"),
                new GbfsFieldError("station_information.json", INVALID_COORDINATES, "station", "44", 4, "lat, lon", "45.1, -181"),
                new GbfsFieldError("station_information.json", INVALID_COORDINATES, "station", null, 5, "lat, lon", "0.0, 0.0"));
    }

    @Test
    void findsInvalidStationCoordinatesV30() {
        String stationInformation = """
                {"last_updated": "%s", "ttl": 0, "version": "3.0", "data": {"stations": [
                  {"station_id": "43", "name": [{"text": "B", "language": "fr"}], "lat": -95, "lon": 200}
                ]}}
                """.formatted(NOW_ISO);

        GbfsFieldErrorExtractor.Result result = validateAndExtract("station_information", stationInformation);
        List<GbfsFieldError> coordinates = GbfsFieldErrorExtractor.findInvalidStationCoordinates("station_information.json",
                stationInformation.getBytes(StandardCharsets.UTF_8));

        assertThat(result.fieldErrors()).isEmpty();
        assertThat(result.otherErrors()).isEmpty();
        assertThat(coordinates).containsExactly(
                new GbfsFieldError("station_information.json", INVALID_COORDINATES, "station", "43", 1, "lat, lon", "-95, 200"));
    }

    private static GbfsFieldErrorExtractor.Result validateAndExtract(String feed, String content) {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        Map<String, InputStream> files = Map.of(feed, new ByteArrayInputStream(bytes));
        ValidationResult validation = GbfsValidatorFactory.getGbfsJsonValidator().validate(files);
        List<FileValidationError> errors = validation.files().get(feed).errors();
        return GbfsFieldErrorExtractor.extract(feed + ".json", errors, bytes);
    }
}
