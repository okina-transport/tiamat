package org.rutebanken.tiamat.general;

import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.lang3.StringUtils;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.rutebanken.tiamat.importer.ImporterUtils;
import org.rutebanken.tiamat.model.*;
import org.rutebanken.tiamat.model.csv.BikeParkingCsvHeader;
import org.rutebanken.tiamat.model.job.AnalyzeImportError;
import org.rutebanken.tiamat.model.job.AnalyzeImportErrorType;
import org.rutebanken.tiamat.rest.dto.DtoBikeParking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class BikesCSVHelper {

    private static final BigDecimal DEFAULT_PARKING_AREA_MAXIMUM_HEIGHT = new BigDecimal(300); // 3 meters
    private static final Pattern patternXlongYlat = Pattern.compile("^-?([0-9]*)\\.{1}\\d{1,20}");

    private static final  String DATA_GOUV_ENDPOINT = "https://api-adresse.data.gouv.fr/reverse/?lat=%s&lon=%s";
    private static final  String GEO_API_GOUV_ENDPOINT = "https://geo.api.gouv.fr/communes?lat=%s&lon=%s&fields=nom,code,codesPostaux&format=json";

    private static final Logger logger = LoggerFactory.getLogger(BikesCSVHelper.class);

    private static final List<String> EXPECTED_HEADERS = BikeParkingCsvHeader.headerNames();

    // values handled when mapping the furniture to a CycleStorageEnumeration
    private static final List<String> MOBILIER_ALLOWED_VALUES = List.of("RACK DOUBLE ETAGE", "RATELIER", "CROCHET", "SUPPORT GUIDON",
            "POTELET", "ARCEAU", "ARCEAU VELO GRANDE TAILLE", "AUCUN EQUIPEMENT", "AUTRE");

    // read with Boolean.parseBoolean, which ignores case
    private static final List<String> BOOLEAN_ALLOWED_VALUES = List.of("true", "false");

    public static List<DtoBikeParking> parseDocument(InputStream csvFile) throws IllegalArgumentException, IOException {

        List<DtoBikeParking> bikeParkingList = new ArrayList<>();
        List<AnalyzeImportError> rowErrors = new ArrayList<>();

        CSVParser parser = CSVHelper.getRecords(csvFile);
        if (parser.getHeaderNames().isEmpty()) {
            throw new AnalyzeImportException(AnalyzeImportErrorType.EMPTY_FILE, "The CSV file is empty");
        }
        CSVHelper.validateHeaders(EXPECTED_HEADERS, parser.getHeaderNames(), "bike parking");

        for (CSVRecord csvRecord : parser) {
            if (ImportErrorLimit.isExceeded(rowErrors.size())) {
                // too many errors: the other rows are not checked
                break;
            }
            RowOutcome outcome = parseRow(csvRecord);
            if (outcome.isSuccess()) {
                bikeParkingList.add(outcome.dtoBikeParking());
            } else {
                rowErrors.addAll(outcome.errors());
            }
        }

        // empty lines are skipped by the parser
        if (parser.getRecordNumber() == 0) {
            throw new AnalyzeImportException(AnalyzeImportErrorType.NO_DATA_ROWS, "The CSV file does not contain any bike parking");
        }

        if (!rowErrors.isEmpty()) {
            throw new AnalyzeImportException(rowErrors);
        }

        return bikeParkingList;
    }

    private static RowOutcome parseRow(CSVRecord csvRecord) {
        // physical line where the record ends: blank lines and multi-line quoted fields are counted
        int line = (int) csvRecord.getParser().getCurrentLineNumber();

        if (csvRecord.size() != EXPECTED_HEADERS.size()) {
            return RowOutcome.failure(AnalyzeImportError.builder()
                    .type(AnalyzeImportErrorType.TEMPLATE)
                    .message("Expected " + EXPECTED_HEADERS.size() + " columns but found " + csvRecord.size())
                    .line(line)
                    .build());
        }

        DtoBikeParking dtoBikeParking;
        try {
            dtoBikeParking = createBikeParkingFromCSVRecord(csvRecord);
        } catch (InvalidCoordinatesException e) {
            return RowOutcome.failure(AnalyzeImportError.builder()
                    .type(AnalyzeImportErrorType.MISSING_DATA)
                    .message("Coordinates are missing or malformed")
                    .line(line)
                    .field(BikeParkingCsvHeader.COORDONNEESXY.value())
                    .build());
        }

        dtoBikeParking.setLine(line);

        List<AnalyzeImportError> validationErrors = validateBikeParking(dtoBikeParking, line);
        validationErrors.addAll(validateNumericFields(dtoBikeParking, line));
        validationErrors.addAll(validateDateFields(dtoBikeParking, line));
        validationErrors.addAll(validateEnumFields(dtoBikeParking, line));
        if (!validationErrors.isEmpty()) {
            return RowOutcome.failure(validationErrors);
        }

        return RowOutcome.success(dtoBikeParking);
    }

    private record RowOutcome(DtoBikeParking dtoBikeParking, List<AnalyzeImportError> errors) {

        static RowOutcome success(DtoBikeParking dtoBikeParking) {
            return new RowOutcome(dtoBikeParking, List.of());
        }

        static RowOutcome failure(AnalyzeImportError error) {
            return new RowOutcome(null, List.of(error));
        }

        static RowOutcome failure(List<AnalyzeImportError> errors) {
            return new RowOutcome(null, errors);
        }

        boolean isSuccess() {
            return errors.isEmpty();
        }
    }

    private static class InvalidCoordinatesException extends RuntimeException {
        InvalidCoordinatesException(String rawValue) {
            super("Malformed coordinates: " + rawValue);
        }
    }

    private static DtoBikeParking createBikeParkingFromCSVRecord(CSVRecord csvRecord) {
        DtoBikeParking dtoBikeParking = new DtoBikeParking();
        dtoBikeParking.setIdLocal(csvRecord.get(0));
        dtoBikeParking.setIdOsm(csvRecord.get(1));
        dtoBikeParking.setCodeCom(csvRecord.get(2));

        String[] coordinates = parseCoordinates(csvRecord.get(3));
        dtoBikeParking.setXlong(coordinates[0]);
        dtoBikeParking.setYlat(coordinates[1]);

        dtoBikeParking.setCapacite(csvRecord.get(4));
        dtoBikeParking.setCapaciteCargo(csvRecord.get(5));
        dtoBikeParking.setTypeAccroche(csvRecord.get(6));
        dtoBikeParking.setMobilier(csvRecord.get(7));
        dtoBikeParking.setAcces(csvRecord.get(8));
        dtoBikeParking.setGratuit(csvRecord.get(9));
        dtoBikeParking.setProtection(csvRecord.get(10));
        dtoBikeParking.setCouverture(csvRecord.get(11));
        dtoBikeParking.setSurveillance(csvRecord.get(12));
        dtoBikeParking.setLumiere(csvRecord.get(13));
        dtoBikeParking.setUrlInfo(csvRecord.get(14));
        dtoBikeParking.setdService(csvRecord.get(15));
        dtoBikeParking.setSource(csvRecord.get(16));
        dtoBikeParking.setProprietaire(csvRecord.get(17));
        dtoBikeParking.setGestionnaire(csvRecord.get(18));
        dtoBikeParking.setDateMaj(csvRecord.get(19));
        dtoBikeParking.setCommentaires(csvRecord.get(20));
        dtoBikeParking.setName(csvRecord.get(21));

        return dtoBikeParking;
    }

    private static String[] parseCoordinates(String rawCoordinates) {
        if (StringUtils.isBlank(rawCoordinates)) {
            throw new InvalidCoordinatesException(rawCoordinates);
        }
        String coordinates = rawCoordinates.replace("[", "").replace("]", "");
        String[] coordinatesTab = coordinates.split(",");
        if (coordinatesTab.length != 2) {
            throw new InvalidCoordinatesException(rawCoordinates);
        }
        return coordinatesTab;
    }

    /**
     * Checks that the numeric fields can be parsed.
     * Empty values are allowed (mandatory fields are checked by {@link #validateBikeParking}).
     *
     * @param line line number in the file, header included
     */
    private static List<AnalyzeImportError> validateNumericFields(DtoBikeParking bikeParking, int line) {
        List<AnalyzeImportError> errors = new ArrayList<>();
        checkInteger(errors, BikeParkingCsvHeader.CAPACITE, bikeParking.getCapacite(), bikeParking.getIdLocal(), line);
        checkInteger(errors, BikeParkingCsvHeader.CAPACITE_CARGO, bikeParking.getCapaciteCargo(), bikeParking.getIdLocal(), line);
        return errors;
    }

    private static void checkInteger(List<AnalyzeImportError> errors, BikeParkingCsvHeader header, String value, String bikeParkingId, int line) {
        if (StringUtils.isEmpty(value)) {
            return;
        }
        try {
            Integer.parseInt(value);
        } catch (NumberFormatException e) {
            errors.add(AnalyzeImportError.builder()
                    .type(AnalyzeImportErrorType.INVALID_FORMAT_NUMBER)
                    .message("Invalid number '" + value + "' in field " + header.value() + " for bike parking with id " + bikeParkingId)
                    .line(line)
                    .field(header.value())
                    .errorValue(value)
                    .build());
        }
    }

    /**
     * Checks that the date fields are ISO dates (yyyy-MM-dd), as expected by the national bike parking schema.
     * Empty values are allowed.
     *
     * @param line line number in the file, header included
     */
    private static List<AnalyzeImportError> validateDateFields(DtoBikeParking bikeParking, int line) {
        List<AnalyzeImportError> errors = new ArrayList<>();
        checkDate(errors, BikeParkingCsvHeader.DATE_MAJ, bikeParking.getDateMaj(), bikeParking.getIdLocal(), line);
        return errors;
    }

    private static void checkDate(List<AnalyzeImportError> errors, BikeParkingCsvHeader header, String value, String bikeParkingId, int line) {
        if (StringUtils.isEmpty(value)) {
            return;
        }
        try {
            LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            errors.add(AnalyzeImportError.builder()
                    .type(AnalyzeImportErrorType.INVALID_FORMAT_DATE)
                    .message("Invalid date '" + value + "' in field " + header.value() + " for bike parking with id " + bikeParkingId + ". Expected format: yyyy-MM-dd")
                    .line(line)
                    .field(header.value())
                    .errorValue(value)
                    .build());
        }
    }

    /**
     * Checks that the fields mapped to an enumeration contain one of the values handled when mapping the bike parkings.
     * Empty values are allowed.
     *
     * @param line line number in the file, header included
     */
    private static List<AnalyzeImportError> validateEnumFields(DtoBikeParking bikeParking, int line) {
        List<AnalyzeImportError> errors = new ArrayList<>();
        checkEnum(errors, BikeParkingCsvHeader.MOBILIER, bikeParking.getMobilier(), MOBILIER_ALLOWED_VALUES, false, bikeParking.getIdLocal(), line);
        checkEnum(errors, BikeParkingCsvHeader.GRATUIT, bikeParking.getGratuit(), BOOLEAN_ALLOWED_VALUES, true, bikeParking.getIdLocal(), line);
        checkEnum(errors, BikeParkingCsvHeader.COUVERTURE, bikeParking.getCouverture(), BOOLEAN_ALLOWED_VALUES, true, bikeParking.getIdLocal(), line);
        return errors;
    }

    private static void checkEnum(List<AnalyzeImportError> errors, BikeParkingCsvHeader header, String value, List<String> allowedValues,
                                  boolean ignoreCase, String bikeParkingId, int line) {
        if (StringUtils.isBlank(value)
                || allowedValues.stream().anyMatch(allowed -> ignoreCase ? allowed.equalsIgnoreCase(value) : allowed.equals(value))) {
            return;
        }
        errors.add(AnalyzeImportError.builder()
                .type(AnalyzeImportErrorType.INVALID_FORMAT_ENUM)
                .message("Invalid value '" + value + "' in field " + header.value() + " for bike parking with id " + bikeParkingId
                        + ". Allowed values: " + String.join(", ", allowedValues))
                .line(line)
                .field(header.value())
                .errorValue(value)
                .allowedValues(allowedValues)
                .build());
    }

    private static List<AnalyzeImportError> validateBikeParking(DtoBikeParking bikeParking, int line) {
        List<AnalyzeImportError> errors = new ArrayList<>();
        if (StringUtils.isBlank(bikeParking.getIdLocal())) {
            errors.add(new AnalyzeImportError(AnalyzeImportErrorType.MISSING_DATA, "ID is required in all your parkings", line, "id_local"));
        }
        if (!patternXlongYlat.matcher(bikeParking.getXlong()).matches()) {
            errors.add(new AnalyzeImportError(AnalyzeImportErrorType.MISSING_DATA, "X Longitude is not correct in the parking with " + bikeParking.getIdLocal(), line, "coordonneesxy"));
        }
        if (!patternXlongYlat.matcher(bikeParking.getYlat()).matches()) {
            errors.add(new AnalyzeImportError(AnalyzeImportErrorType.MISSING_DATA, "Y Latitude is not correct in the parking with " + bikeParking.getIdLocal(), line, "coordonneesxy"));
        }
        if (StringUtils.isBlank(bikeParking.getCapacite())) {
            errors.add(new AnalyzeImportError(AnalyzeImportErrorType.MISSING_DATA, "Capacity is required in all your bike parkings", line, "capacite"));
        }
        if (StringUtils.isBlank(bikeParking.getTypeAccroche())) {
            errors.add(new AnalyzeImportError(AnalyzeImportErrorType.MISSING_DATA, "Hook type is required in all your bike parkings", line, "type_accroche"));
        }
        return errors;
    }

    /**
     * Fails if several bike parkings share the same local ID.
     *
     * @throws DuplicatedIdentifierException with one duplicate per repeated bike parking
     */
    public static void checkDuplicatedBikeParkings(List<DtoBikeParking> bikeParkings, String fileName) throws DuplicatedIdentifierException {
        Set<String> seenIds = new HashSet<>();
        List<DtoBikeParking> duplicatedBikeParkings = bikeParkings.stream()
                .filter(bikeParking -> !seenIds.add(bikeParking.getIdLocal()))
                .toList();

        if (!duplicatedBikeParkings.isEmpty()) {
            String duplicatesMsg = duplicatedBikeParkings.stream()
                    .map(DtoBikeParking::getIdLocal)
                    .collect(Collectors.joining(","));
            List<DuplicatedIdentifierException.Duplicate> duplicates = duplicatedBikeParkings.stream()
                    .map(bikeParking -> new DuplicatedIdentifierException.Duplicate(bikeParking.getIdLocal(), bikeParking.getLine()))
                    .toList();
            throw new DuplicatedIdentifierException("There are duplicated bike parkings in your CSV File 'With the same ID'. Duplicates:" + duplicatesMsg,
                    fileName, BikeParkingCsvHeader.ID_LOCAL.value(), duplicates);
        }
    }


    public static List<Parking> mapFromDtoToEntityParking(List<DtoBikeParking> dtoParkingsCSV, boolean isRentalBike) throws IllegalArgumentException{
        return dtoParkingsCSV.stream().map(bikeParkingDto -> {

            Parking parking = new Parking();

            parking.setOriginalId(bikeParkingDto.getIdLocal());

            parking.setDescription(new EmbeddableMultilingualString(bikeParkingDto.getCommentaires()));
            if (bikeParkingDto.getName() != null && !bikeParkingDto.getName().isEmpty()) {
                parking.setName(new EmbeddableMultilingualString(bikeParkingDto.getName()));
            } else {
                parking.setName(new EmbeddableMultilingualString(buildBikeParkingName(bikeParkingDto, isRentalBike)));
            }

            //Emplacement du parking
            parking.setCentroid(ImporterUtils.createPoint(Double.parseDouble(bikeParkingDto.getXlong()), Double.parseDouble(bikeParkingDto.getYlat())));


            if (Boolean.parseBoolean(bikeParkingDto.getCouverture())) {
                parking.setCovered(CoveredEnumeration.COVERED);
            }

            // Parking type
            if(isRentalBike){
                parking.setParkingType(ParkingTypeEnumeration.CYCLE_RENTAL);
            } else{
                parking.setParkingType(ParkingTypeEnumeration.OTHER);
            }

            parking.setParkingLayout(ParkingLayoutEnumeration.UNDEFINED);
            parking.getParkingVehicleTypes().add(ParkingVehicleEnumeration.PEDAL_CYCLE);

            // Parking type ref
            if ("CONSIGNE COLLECTIVE FERMEE".equals(bikeParkingDto.getProtection())) {
                parking.setTypeOfParkingRef("SecureBikeParking");
            } else if ("BOX INDIVIDUEL FERME".equals(bikeParkingDto.getProtection())) {
                parking.setTypeOfParkingRef("IndividualBox");
            } else {
                parking.setTypeOfParkingRef("BikeParking");
            }

            if (Boolean.parseBoolean(bikeParkingDto.getSurveillance()) || "CONSIGNE COLLECTIVE FERMEE".equals(bikeParkingDto.getProtection())) {
                parking.setSecure(true);
            }

            //Capacité totale du parking
            ParkingCapacity totalCapacity = new ParkingCapacity();
            totalCapacity.setParkingUserType(ParkingUserEnumeration.ALL_USERS);
            BigInteger totalCap = new BigInteger(bikeParkingDto.getCapacite());
            parking.setTotalCapacity(totalCap);
            totalCapacity.setNumberOfSpaces(totalCap);


            ParkingProperties parkingProps = new ParkingProperties();
            parkingProps.getParkingVehicleTypes().add(ParkingVehicleEnumeration.PEDAL_CYCLE);
            parkingProps.setSpaces(new ArrayList<>());
            parkingProps.getSpaces().add(totalCapacity);
            parking.setParkingProperties(new ArrayList<>());
            parking.getParkingProperties().add(parkingProps);

            // Place equipments
            PlaceEquipment placeEquipment = new PlaceEquipment();
            CycleStorageEquipment cycleStorageEquipment = new CycleStorageEquipment();
            cycleStorageEquipment.setNumberOfSpaces(BigInteger.valueOf(Long.parseLong(bikeParkingDto.getCapacite())));

            switch (bikeParkingDto.getMobilier()){
                case "RACK DOUBLE ETAGE":
                case "RATELIER":
                    cycleStorageEquipment.setCycleStorageType(CycleStorageEnumeration.RACKS);
                case "CROCHET":
                case "SUPPORT GUIDON":
                case "POTELET":
                case "ARCEAU":
                case "ARCEAU VELO GRANDE TAILLE":
                    cycleStorageEquipment.setCycleStorageType(CycleStorageEnumeration.RAILINGS);
                    break;
                case "AUCUN EQUIPEMENT":
                case "AUTRE":
                    cycleStorageEquipment.setCycleStorageType(CycleStorageEnumeration.OTHER);
                    break;
            }

            if ("BOX INDIVIDUEL FERME".equals(bikeParkingDto.getProtection())) {
                cycleStorageEquipment.setCage(true);
            }
            if (Boolean.parseBoolean(bikeParkingDto.getCouverture())) {
                cycleStorageEquipment.setCovered(true);
            }
            placeEquipment.getInstalledEquipment().add(cycleStorageEquipment);

            parking.setPlaceEquipments(placeEquipment);


            Optional<String> inseeOpt = ImporterUtils.getInseeFromLatLng(parking.getCentroid().getX(), parking.getCentroid().getY());
            parking.setInsee(inseeOpt.orElse(bikeParkingDto.getCodeCom()));



            // Parking vehicle types
            parking.getParkingVehicleTypes().add(ParkingVehicleEnumeration.PEDAL_CYCLE);


            //Gratuité du parking ou non
            if (bikeParkingDto.getGratuit() != null) {
                if (Boolean.parseBoolean(bikeParkingDto.getGratuit())) {
                    parking.getParkingPaymentProcess().add(ParkingPaymentProcessEnumeration.FREE);
                } else {
                    parking.getParkingPaymentProcess().add(ParkingPaymentProcessEnumeration.PAY_AND_DISPLAY);
                    parking.getParkingPaymentProcess().add(ParkingPaymentProcessEnumeration.PAY_BY_PREPAID_TOKEN);
                    parking.getParkingPaymentProcess().add(ParkingPaymentProcessEnumeration.PAY_BY_MOBILE_DEVICE);
                }
            }

            parking.setParkingAreas(List.of(toParkingArea(parking, SpecificParkingAreaUsageEnumeration.PEDAL_CYCLE)));

            // Parking key values
            Set<String> existingIdLocal = parking.getOrCreateValues("id_local");
            existingIdLocal.add(bikeParkingDto.getIdLocal());

            if(StringUtils.isNotEmpty(bikeParkingDto.getIdOsm())){
                Set<String> existingIdOsm = parking.getOrCreateValues("id_osm");
                existingIdOsm.add(bikeParkingDto.getIdOsm());
            }

            Set<String> existingDService = parking.getOrCreateValues("d_service");
            existingDService.add(bikeParkingDto.getdService());

            Set<String> existingSource = parking.getOrCreateValues("source");
            existingSource.add(bikeParkingDto.getSource());

            Set<String> existingProprietaire = parking.getOrCreateValues("proprietaire");
            existingProprietaire.add(bikeParkingDto.getProprietaire());

            Set<String> existingGestionnaire = parking.getOrCreateValues("gestionnaire");
            existingGestionnaire.add(bikeParkingDto.getGestionnaire());

            if (StringUtils.isNotBlank(bikeParkingDto.getGestionnaire())) {
                parking.setOperator(bikeParkingDto.getGestionnaire().trim());
            } else if (StringUtils.isNotBlank(bikeParkingDto.getProprietaire())) {
                parking.setOperator(bikeParkingDto.getProprietaire().trim());
            }

            Set<String> existingDateMaj = parking.getOrCreateValues("date_maj");
            existingDateMaj.add(bikeParkingDto.getDateMaj());

            Set<String> hookType = parking.getOrCreateValues("hook_type");
            hookType.add(bikeParkingDto.getTypeAccroche());

            Set<String> importedId = parking.getOrCreateValues("imported-id");
            importedId.add(bikeParkingDto.getIdLocal());

            return parking;
        }).collect(Collectors.toList());
    }

    private static ParkingArea toParkingArea(Parking parking, SpecificParkingAreaUsageEnumeration specificParkingAreaUsage) {
        ParkingArea parkingArea = new ParkingArea();
        parkingArea.setName(new EmbeddableMultilingualString(parking.getName().toString()));
        parkingArea.setTotalCapacity(parking.getTotalCapacity());
        parkingArea.setSpecificParkingAreaUsage(specificParkingAreaUsage);
        // maximumHeight is required by Netex Parking FRANCE profile v1.2
        // We put 3 meters as default value to be compliant
        parkingArea.setMaximumHeight(DEFAULT_PARKING_AREA_MAXIMUM_HEIGHT);
        // siteRef.ref is also required by Netex Parking FRANCE profile v1.2
        SiteRefStructure siteRefStructure = new SiteRefStructure();
        siteRefStructure.setRef(parking.getNetexId());
        parkingArea.setSiteRef(new SiteRefStructure());
        return parkingArea;
    }

    private static String buildBikeParkingName(DtoBikeParking bikeParkingDto, Boolean isRentalBike) {
        String type = "";
        if (isRentalBike) {
            type = "VLS";
        } else if ("CONSIGNE COLLECTIVE FERMEE".equals(bikeParkingDto.getProtection())) {
            type = "CONSIGNE VELO";
        } else if ("BOX INDIVIDUEL FERME".equals(bikeParkingDto.getProtection())) {
            type = "BOX VELO";
        } else {
            type = "STATION VELO";
        }

        final String dataGouvUrl = String.format(DATA_GOUV_ENDPOINT, bikeParkingDto.getYlat(), bikeParkingDto.getXlong());
        final String geoApiGouvUrl = String.format(GEO_API_GOUV_ENDPOINT, bikeParkingDto.getXlong(), bikeParkingDto.getYlat());
        RestTemplate restTemplate = new RestTemplate();

        ResponseEntity response = null;
        String city = "";
        String street = "";

        try {
            response = restTemplate.exchange(dataGouvUrl, HttpMethod.GET, HttpEntity.EMPTY, String.class);
            JSONObject body = new JSONObject(getNonNullBody(response, dataGouvUrl));

            if (body.getJSONArray("features") != null && body.getJSONArray("features").length() > 0) {

                JSONObject properties = body.getJSONArray("features").getJSONObject(0).getJSONObject("properties");
                city = properties.has("city") ? properties.getString("city") : "";
                street = properties.has("street") ? properties.getString("street") : "";

                return "[" + type + "], " + city + ", " + street;
            } else {

                response = restTemplate.exchange(geoApiGouvUrl, HttpMethod.GET, HttpEntity.EMPTY, Object.class);
                body = new JSONObject(getNonNullBody(response, geoApiGouvUrl));

                if (body.getString("nom") != null && !body.getString("nom").isEmpty()) {
                    city = body.getString("nom");
                    return "[" + type + "], " + city;
                } else {
                    throw new IllegalArgumentException("Impossible de trouver le nom du parking suivant : " + bikeParkingDto.getIdLocal());
                }
            }
        } catch (RestClientException | JSONException | IllegalArgumentException e) {
            logger.error("Error on parking name build", e);
            logger.error("dataGouvUrl : " + dataGouvUrl);
            logger.error("geoApiGouvUrl : " + geoApiGouvUrl);
            if (response != null && response.getBody() != null){
                logger.error(response.getBody().toString());
            }

            StringBuilder sb = new StringBuilder();
            sb.append("[" + type + "]");

            if (StringUtils.isNotEmpty(city)){
                sb.append(", " + city);
            }

            if (StringUtils.isNotEmpty(street)){
                sb.append(", " + street);
            }
            return sb.toString();
        }
    }

    /**
     * Returns the body of the response as a String
     * @throws IllegalArgumentException if the response has no body
     */
    private static String getNonNullBody(ResponseEntity<?> response, String url) {
        if (response == null || response.getBody() == null) {
            throw new IllegalArgumentException("Empty response body from " + url);
        }
        return response.getBody().toString();
    }
}
