package org.rutebanken.tiamat.general;

import jakarta.xml.bind.JAXBElement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rutebanken.netex.model.*;
import org.rutebanken.tiamat.TiamatIntegrationTest;
import org.rutebanken.tiamat.exporter.StreamingPublicationDelivery;
import org.rutebanken.tiamat.model.job.*;
import org.rutebanken.tiamat.netex.validation.NetexXmlReferenceValidator;
import org.rutebanken.tiamat.repository.JobRepository;
import org.rutebanken.tiamat.rest.netex.publicationdelivery.PublicationDeliveryUnmarshaller;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.xml.datatype.DatatypeFactory;
import java.io.*;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class ParkingNetexProfileConformityTest extends TiamatIntegrationTest {

    private static final String RESOURCES_DIR = "src/test/resources/manualImports/parkingsNetex/";
    private static final String COMPLETE_FILE = "parkings_v1.2_profil_complet.xml";
    private static final String COMPLETE_PARKING_ID = "FR:69123:Parking:complet:LOC";
    private static final String LEVEL_PARKING_ID = "FR:69123:Parking:niveau1:LOC";
    private static final String FRENCH_PROFILE_FILE = "parkings_profil_france_nantes.xml";
    private static final String FRENCH_PROFILE_PARKING_ID = "FR:44109:Parking:0400001:LOC";

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private ImportJobWorkerBuilder importJobWorkerBuilder;

    @Autowired
    private StreamingPublicationDelivery streamingPublicationDelivery;

    @Autowired
    private PublicationDeliveryUnmarshaller publicationDeliveryUnmarshaller;

    @Autowired
    private NetexXmlReferenceValidator netexXmlReferenceValidator;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void bindRequestScope() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    @AfterEach
    void unbindRequestScope() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void importsAndKeepsAllProfileFields() throws IOException {
        Job job = runNetexParkingImport(RESOURCES_DIR + COMPLETE_FILE);

        assertThat(job.getStatus()).isEqualTo(JobStatus.FINISHED);
        assertThat(job.getErrors()).isNullOrEmpty();

        transactionTemplate.executeWithoutResult(status -> {
            var parking = findImportedParking(COMPLETE_PARKING_ID);

            assertThat(parking.getName().getValue()).isEqualTo("Parking Saint-Jean");
            assertThat(parking.getParkingShortName().getValue()).isEqualTo("P Saint-Jean");
            assertThat(parking.getDescription().getValue()).isEqualTo("Parking en ouvrage ; accès par la rue Saint-Jean");
            assertThat(parking.getPrivateCode().getValue()).isEqualTo("SJ01");
            assertThat(parking.getPublicCode()).isEqualTo("SJ");
            assertThat(parking.getUrl()).isEqualTo("https://www.example.org/parkings/saint-jean");
            assertThat(parking.getTopographicPlaceRefId()).isEqualTo("FR:TopographicPlace:69385");
            assertThat(parking.getValidBetween().getFromDate()).isEqualTo(java.time.LocalDateTime.of(2025, 6, 1, 0, 0).atZone(java.time.ZoneId.of("Europe/Paris")).toInstant());
            assertThat(parking.getValidBetween().getToDate()).isEqualTo(java.time.LocalDateTime.of(2030, 12, 31, 0, 0).atZone(java.time.ZoneId.of("Europe/Paris")).toInstant());
            assertThat(parking.getParkingType()).isEqualTo(org.rutebanken.tiamat.model.ParkingTypeEnumeration.OTHER);
            assertThat(parking.getParkingTypeRef()).isEqualTo("PROV1:TypeOfParking:parcRelaisVelo");
            assertThat(parking.getTypeOfParkingName()).isEqualTo("Parc relais vélo");
            assertThat(parking.getParkingLayout()).isEqualTo(org.rutebanken.tiamat.model.ParkingLayoutEnumeration.MULTISTOREY);
            assertThat(parking.getNumberOfParkingLevels()).isEqualTo(BigInteger.TWO);
            assertThat(parking.getPrincipalCapacity()).isEqualTo(BigInteger.valueOf(300));
            assertThat(parking.getTotalCapacity()).isEqualTo(BigInteger.valueOf(320));
            assertThat(parking.isOvernightParkingPermitted()).isTrue();
            assertThat(parking.isProhibitedForHazardousMaterials()).isTrue();
            assertThat(parking.isRechargingAvailable()).isTrue();
            assertThat(parking.isSecure()).isFalse();
            assertThat(parking.isRealTimeOccupancyAvailable()).isTrue();
            assertThat(parking.isFreeParkingOutOfHours()).isFalse();
            assertThat(parking.getDefaultCurrency()).isEqualTo("EUR");
            assertThat(parking.getCurrenciesAccepted()).containsExactly("EUR", "CHF");
            assertThat(parking.getCardsAccepted()).containsExactly("CB", "VISA");
            assertThat(parking.getBookingUrl()).isEqualTo("https://www.example.org/reservation");
            assertThat(parking.getPaymentByMobile().getPhoneNumberToPay()).isEqualTo("0102030405");
            assertThat(parking.getPaymentByMobile().getSupportPhoneNumber()).isEqualTo("0607080910");
            assertThat(parking.getPaymentByMobile().getPaymentUrl()).isEqualTo("https://www.example.org/paiement");
            assertThat(parking.getPaymentByMobile().getPaymentAppDownloadUrl()).isEqualTo("https://www.example.org/application");
            assertThat(parking.getTransportTypes()).hasSize(1);
            assertThat(parking.getTypeOfPaymentMethods()).hasSize(1);
            assertThat(parking.getTypeOfPaymentMethods().getFirst().getName().getValue()).isEqualTo("Carte résident");

            assertThat(parking.getInsee()).isEqualTo("69385");
            assertThat(parking.getAddress()).isEqualTo("12 rue Saint-Jean");
            var postalAddress = parking.getPostalAddress();
            assertThat(postalAddress.getAddressLine2()).isEqualTo("Entrée côté Saône");
            assertThat(postalAddress.getHouseNumber()).isEqualTo("12");
            assertThat(postalAddress.getBuildingName()).isEqualTo("Résidence Saint-Jean");
            assertThat(postalAddress.getStreet()).isEqualTo("rue Saint-Jean");
            assertThat(postalAddress.getTown()).isEqualTo("Lyon");
            assertThat(postalAddress.getSuburb()).isEqualTo("Vieux Lyon");
            assertThat(postalAddress.getPostCode()).isEqualTo("69005");
            assertThat(postalAddress.getPostCodeExtension()).isEqualTo("CEDEX 05");
            assertThat(postalAddress.getCountryRef()).isEqualTo("fr");
            assertThat(postalAddress.getCountryName()).isEqualTo("France");

            assertThat(parking.getSiret()).isEqualTo("21690123100011");
            assertThat(parking.getOwnerName()).isEqualTo("Métropole de Lyon");
            assertThat(parking.getOwnerOrganisationType()).isEqualTo("authority");
            assertThat(parking.getOperatorSiret()).isEqualTo("44306184100047");
            assertThat(parking.getOperator()).isEqualTo("Lyon Parc Auto");
            assertThat(parking.getOperatorOrganisationType()).isEqualTo("operator");

            assertThat(parking.getAvailabilityConditions()).hasSize(2);
            var opening = parking.getAvailabilityConditions().stream().filter(c -> c.isAvailable()).findFirst().orElseThrow();
            assertThat(opening.getValidBetween().getFromDate()).isNotNull();
            assertThat(opening.getValidBetween().getToDate()).isNotNull();
            assertThat(opening.getDayTypes()).hasSize(3);
            assertThat(opening.getDayTypes()).filteredOn(dayType -> dayType.getName() != null && "Samedi".equals(dayType.getName().getValue())).hasSize(1);
            assertThat(opening.getDayTypes()).anySatisfy(dayType -> {
                assertThat(dayType.getDaysOfWeek()).containsExactly(org.rutebanken.tiamat.model.DayOfWeekEnumeration.SATURDAY);
                assertThat(dayType.getTimeBand()).extracting(org.rutebanken.tiamat.model.TimeBand::getStartTime).containsExactly(LocalTime.of(8, 0));
            });
            assertThat(opening.getDayTypes()).anySatisfy(dayType -> {
                assertThat(dayType.getEarliestTime()).isEqualTo(LocalTime.of(9, 30));
                assertThat(dayType.getDayLength()).hasToString("PT4H");
            });
            var closing = parking.getAvailabilityConditions().stream().filter(c -> !c.isAvailable()).findFirst().orElseThrow();
            assertThat(closing.getDayTypes()).hasSize(1);
            var holidays = closing.getDayTypes().iterator().next();
            assertThat(holidays.getHolidayTypes()).containsExactly(org.rutebanken.tiamat.model.HolidayTypeEnumeration.NATIONAL_HOLIDAY);
            assertThat(holidays.getAdditionalPropertiesOfDay()).hasSize(1);
            assertThat(holidays.getAdditionalPropertiesOfDay().getFirst().daysOfWeekList()).containsExactly(org.rutebanken.tiamat.model.DayOfWeekEnumeration.SUNDAY);
            assertThat(holidays.getAdditionalPropertiesOfDay().getFirst().holidayTypesList()).containsExactly(org.rutebanken.tiamat.model.HolidayTypeEnumeration.SCHOOL_DAY);
            var criteria = holidays.getAdditionalPropertiesOfDay().getFirst().getCriteria();
            assertThat(criteria.getName()).isEqualTo("Dimanches de marché en été");
            assertThat(criteria.getWeeksOfMonth()).isEqualTo("1 3");
            assertThat(criteria.getMonthOfYear()).isEqualTo("--07");
            assertThat(criteria.getSeasons()).isEqualTo("Summer");
            assertThat(criteria.getDayEvent()).isEqualTo("marketDay");
            assertThat(criteria.getCrowding()).isEqualTo("busy");

            assertThat(parking.getParkingProperties()).hasSize(1);
            var properties = parking.getParkingProperties().getFirst();
            assertThat(properties.getParkingVehicleTypes()).containsExactly(
                    org.rutebanken.tiamat.model.ParkingVehicleEnumeration.CAR, org.rutebanken.tiamat.model.ParkingVehicleEnumeration.OTHER);
            assertThat(properties.getTransportTypeRefs()).containsExactly("PROV1:TransportType:GPL");
            assertThat(properties.getParkingStayList()).containsExactly(
                    org.rutebanken.tiamat.model.ParkingStayEnumeration.SHORT_STAY, org.rutebanken.tiamat.model.ParkingStayEnumeration.LONG_TERM);
            assertThat(properties.getMaximumStay()).hasToString("PT24H");
            assertThat(properties.getSecureParking()).isFalse();
            assertThat(properties.getBayGeometry()).isEqualTo(org.rutebanken.tiamat.model.BayGeometryEnumeration.ORTHOGONAL);
            assertThat(properties.getParkingVisibility()).isEqualTo(org.rutebanken.tiamat.model.ParkingVisibilityEnumeration.DEMARCATED);
            assertThat(properties.getSpaces()).hasSize(2);
            assertThat(properties.getSpaces()).anySatisfy(capacity -> {
                assertThat(capacity.getTransportTypeRef()).isEqualTo("PROV1:TransportType:GPL");
                assertThat(capacity.getParkingStayType()).isEqualTo(org.rutebanken.tiamat.model.ParkingStayEnumeration.LONG_TERM);
            });

            assertThat(parking.getParkingAreas()).hasSize(3);
            assertThat(parking.getParkingAreas()).extracting(org.rutebanken.tiamat.model.ParkingArea::getSpecificParkingAreaUsage)
                    .containsExactlyInAnyOrder(org.rutebanken.tiamat.model.SpecificParkingAreaUsageEnumeration.PARK_AND_RIDE,
                            org.rutebanken.tiamat.model.SpecificParkingAreaUsageEnumeration.CARPOOL,
                            org.rutebanken.tiamat.model.SpecificParkingAreaUsageEnumeration.CARSHARE);
            var level0 = parking.getParkingAreas().stream()
                    .filter(area -> area.getSpecificParkingAreaUsage() == org.rutebanken.tiamat.model.SpecificParkingAreaUsageEnumeration.PARK_AND_RIDE)
                    .findFirst().orElseThrow();
            assertThat(level0.getDescription().getValue()).isEqualTo("Places PMR et P+R");
            assertThat(level0.getParkingPaymentCode()).isEqualTo("N0");
            assertThat(level0.getMaximumLength()).isEqualByComparingTo("5.5");
            assertThat(level0.getMaximumWidth()).isEqualByComparingTo("2.5");
            assertThat(level0.getMaximumHeight()).isEqualByComparingTo("1.9");
            assertThat(level0.getMaximumWeight()).isEqualByComparingTo("3500");
            assertThat(level0.getNumberOfBaysWithRecharging()).isEqualTo(BigInteger.valueOf(4));
            assertThat(level0.getAccessibilityAssessment()).isNotNull();
            assertThat(level0.getParkingProperties().getSpaces()).hasSize(1);
            assertThat(level0.getBays()).hasSize(1);
            var carpool = parking.getParkingAreas().stream()
                    .filter(area -> area.getSpecificParkingAreaUsage() == org.rutebanken.tiamat.model.SpecificParkingAreaUsageEnumeration.CARPOOL)
                    .findFirst().orElseThrow();
            assertThat(carpool.getPublicUse()).isEqualTo(org.rutebanken.tiamat.model.PublicUseEnumeration.PUBLIC_ONLY);
            assertThat(carpool.getSiteRef()).isNotNull();

            assertThat(parking.getVehicleEntrances()).hasSize(1);
            var vehicleEntrance = parking.getVehicleEntrances().getFirst();
            assertThat(vehicleEntrance.getEntranceKind()).isEqualTo(org.rutebanken.tiamat.model.EntranceEnumeration.GATE);
            assertThat(vehicleEntrance.getEntry()).isTrue();
            assertThat(vehicleEntrance.getExit()).isFalse();
            assertThat(vehicleEntrance.getEntranceHeight()).isEqualByComparingTo("1.9");
            assertThat(vehicleEntrance.getAreaRef()).isEqualTo("PROV1:ParkingArea:niveau0:LOC");
            assertThat(parking.getPassengerEntrances()).hasSize(1);
            var passengerEntrance = parking.getPassengerEntrances().getFirst();
            assertThat(passengerEntrance.getDescription().getValue()).isEqualTo("Escalier et ascenseur");
            assertThat(passengerEntrance.getEntrancePublicCode()).isEqualTo("P1");
            assertThat(passengerEntrance.getLongitude()).isEqualByComparingTo("4.8273");

            assertThat(parking.getAccessibilityAssessment().getMobilityImpairedAccess())
                    .isEqualTo(org.rutebanken.tiamat.model.LimitationStatusEnumeration.PARTIAL);
            assertThat(parking.getPlaceEquipments().getInstalledEquipment()).hasSize(4);
            var charging = parking.getPlaceEquipments().getInstalledEquipment().stream()
                    .filter(org.rutebanken.tiamat.model.VehicleChargingEquipment.class::isInstance)
                    .map(org.rutebanken.tiamat.model.VehicleChargingEquipment.class::cast)
                    .findFirst().orElseThrow();
            assertThat(charging.isFreeRecharging()).isFalse();
            assertThat(charging.isReservationRequired()).isTrue();
            assertThat(charging.getReservationUrl()).isEqualTo("https://www.example.org/recharge");
            assertThat(charging.getMaximumPower()).isEqualByComparingTo("22000");
            assertThat(charging.getGridVoltage()).isEqualByComparingTo("400");
            assertThat(charging.getNetexId()).doesNotStartWith("PROV1");
            var refuelling = parking.getPlaceEquipments().getInstalledEquipment().stream()
                    .filter(org.rutebanken.tiamat.model.RefuellingEquipment.class::isInstance)
                    .map(org.rutebanken.tiamat.model.RefuellingEquipment.class::cast)
                    .findFirst().orElseThrow();
            assertThat(refuelling.getFuelType()).isEqualTo(org.rutebanken.tiamat.model.FuelTypeEnumeration.LIQUID_GAS);

            assertThat(parking.getGated()).isEqualTo(org.rutebanken.tiamat.model.GatedEnumeration.GATED_AREA);
            assertThat(parking.getLighting()).isEqualTo(org.rutebanken.tiamat.model.LightingEnumeration.WELL_LIT);
            assertThat(parking.getImage()).isEqualTo("https://www.example.org/parkings/saint-jean.jpg");
            assertThat(level0.getGated()).isEqualTo(org.rutebanken.tiamat.model.GatedEnumeration.OPEN_AREA);
            assertThat(level0.getLighting()).isEqualTo(org.rutebanken.tiamat.model.LightingEnumeration.POORLY_LIT);
            assertThat(level0.getImage()).isEqualTo("https://www.example.org/parkings/niveau0.jpg");
            assertThat(level0.getBays().getFirst().getLighting()).isEqualTo(org.rutebanken.tiamat.model.LightingEnumeration.WELL_LIT);
            assertThat(vehicleEntrance.getGated()).isEqualTo(org.rutebanken.tiamat.model.GatedEnumeration.GATED_AREA);
            assertThat(vehicleEntrance.getLighting()).isEqualTo(org.rutebanken.tiamat.model.LightingEnumeration.UNLIT);

            assertThat(parking.getValidityTriggers()).hasSize(1);
            var matchTrigger = parking.getValidityTriggers().getFirst();
            assertThat(matchTrigger.getImportedId()).isEqualTo("PROV1:ValidityTrigger:match");
            assertThat(matchTrigger.getName()).isEqualTo("Jour de match");
            assertThat(matchTrigger.getDescription()).isEqualTo("Fermeture les soirs de match au stade");
            assertThat(matchTrigger.getTriggerObjectRef()).isEqualTo("PublicEvent");
            assertThat(matchTrigger.getPrivateCode()).isEqualTo("MATCH");
            assertThat(closing.getWithConditionRef()).isEqualTo("PROV1:ValidityTrigger:match");

            assertThat(parking.getResponsibilityRoles()).hasSize(3);
            var planning = parking.getResponsibilityRoles().stream()
                    .filter(role -> "Planning".equals(role.getStakeholderRoleTypes())).findFirst().orElseThrow();
            assertThat(planning.getDataRoleTypes()).isEqualTo("creates");
            assertThat(planning.getTypeOfResponsibilityRoleRef()).isEqualTo("PROV1:TypeOfResponsibilityRole:delegation");
            assertThat(planning.getTypeOfResponsibilityRoleExternal()).isFalse();
            assertThat(planning.getTypeOfResponsibilityRoleName()).isEqualTo("Délégation de service public");
            assertThat(planning.getTypeOfResponsibilityRoleShortName()).isEqualTo("DSP");
            assertThat(planning.getTypeOfResponsibilityRoleDescription()).isEqualTo("Contrat de délégation 2024-2034");
            assertThat(planning.getTypeOfResponsibilityRolePrivateCode()).isEqualTo("DSP-2024");
            assertThat(planning.getRoleDescription()).isEqualTo("Planification de l'offre de stationnement");
            assertThat(planning.getOrganisationNetexClass()).isEqualTo("Authority");
            assertThat(planning.getOrganisationLegalName()).isEqualTo("Région Auvergne-Rhône-Alpes");
            assertThat(planning.getEmail()).isEqualTo("mobilite@example.org");
            var operation = parking.getResponsibilityRoles().stream()
                    .filter(role -> "Operation".equals(role.getStakeholderRoleTypes())).findFirst().orElseThrow();
            assertThat(operation.getOperatorRef()).isTrue();
            assertThat(operation.getTypeOfResponsibilityRoleRef()).isEqualTo("FR:TypeOfResponsibilityRole:concession");
            assertThat(operation.getTypeOfResponsibilityRoleExternal()).isTrue();
            assertThat(operation.getContactPerson()).isEqualTo("Service clients");
            assertThat(operation.getFurtherDetails()).isEqualTo("Du lundi au samedi");

            var levelParking = findImportedParking(LEVEL_PARKING_ID);
            assertThat(levelParking.getParentParkingRef()).isEqualTo(COMPLETE_PARKING_ID);
            assertThat(levelParking.getAvailabilityConditions()).hasSize(2);
            assertThat(levelParking.getAvailabilityConditions()).filteredOn(c -> c.isAvailable()).hasSize(1)
                    .allSatisfy(condition -> assertThat(condition.getTimeBands()).hasSize(1));
            var exceptionalClosing = levelParking.getAvailabilityConditions().stream().filter(c -> !c.isAvailable()).findFirst().orElseThrow();
            assertThat(exceptionalClosing.getOperatingDays()).extracting(org.rutebanken.tiamat.model.OperatingDayValue::getCalendarDate)
                    .containsExactly(LocalDateTime.of(2026, 12, 25, 0, 0), LocalDateTime.of(2026, 12, 31, 0, 0));
            assertThat(exceptionalClosing.getOperatingDays().get(1).getEarliestTime()).isEqualTo(LocalTime.of(18, 0));
            assertThat(exceptionalClosing.getOperatingDays().get(1).getDayLength()).hasToString("PT6H");
            assertThat(exceptionalClosing.getOperatingDays().get(1).getName()).isEqualTo("Saint-Sylvestre");
            assertThat(exceptionalClosing.getWithConditionRef()).isEqualTo("PROV1:ValidityTrigger:travaux");
            assertThat(levelParking.getValidityTriggers()).hasSize(1).allSatisfy(trigger -> {
                        assertThat(trigger.getName()).isEqualTo("Travaux de voirie");
                        assertThat(trigger.getTriggerObjectRefNameOfClass()).isEqualTo("MiscellaneousReason");
                    });
            assertThat(levelParking.isSecure()).isFalse();
            assertThat(levelParking.isFreeParkingOutOfHours()).isFalse();
            assertThat(levelParking.getValidBetween()).isNull();
        });
    }

    @Test
    void exportsImportedParkingsWithoutLoss() throws Exception {
        assertThat(runNetexParkingImport(RESOURCES_DIR + COMPLETE_FILE).getStatus()).isEqualTo(JobStatus.FINISHED);

        byte[] exportedXml = exportParkings();
        netexXmlReferenceValidator.validateNetexReferences(new ByteArrayInputStream(exportedXml), "parkings exportés");
        PublicationDeliveryStructure exported = publicationDeliveryUnmarshaller.unmarshal(new ByteArrayInputStream(exportedXml));

        List<JAXBElement<? extends EntityStructure>> members = members(exported);
        Parking parking = exportedParking(members, "complet");

        assertThat(parking.getName().getValue()).isEqualTo("Parking Saint-Jean");
        assertThat(parking.getShortName().getValue()).isEqualTo("P Saint-Jean");
        assertThat(parking.getDescription().getValue()).isEqualTo("Parking en ouvrage ; accès par la rue Saint-Jean");
        assertThat(parking.getPrivateCode().getValue()).isEqualTo("SJ01");
        assertThat(parking.getPublicCode()).isEqualTo("SJ");
        assertThat(parking.getInfoLinks().getInfoLink()).extracting(InfoLinkStructure::getValue)
                .containsExactly("https://www.example.org/parkings/saint-jean");
        assertThat(parking.getCentroid().getLocation().getLongitude()).isEqualByComparingTo("4.8271");
        assertThat(parking.getTopographicPlaceRef().getRef()).isEqualTo("FR:TopographicPlace:69385");
        assertThat(parking.getParkingType()).isEqualTo(ParkingTypeEnumeration.OTHER);
        assertThat(parking.getParkingVehicleTypes()).containsExactly(ParkingVehicleEnumeration.CAR, ParkingVehicleEnumeration.OTHER);
        assertThat(parking.getVehicleTypes().getTransportTypeRef()).hasSize(1);
        assertThat(parking.getParkingLayout()).isEqualTo(ParkingLayoutEnumeration.MULTISTOREY);
        assertThat(parking.getNumberOfParkingLevels()).isEqualTo(BigInteger.TWO);
        assertThat(parking.getPrincipalCapacity()).isEqualTo(BigInteger.valueOf(300));
        assertThat(parking.getTotalCapacity()).isEqualTo(BigInteger.valueOf(320));
        assertThat(parking.isOvernightParkingPermitted()).isTrue();
        assertThat(parking.isProhibitedForHazardousMaterials()).isTrue();
        assertThat(parking.isRechargingAvailable()).isTrue();
        assertThat(parking.isSecure()).isFalse();
        assertThat(parking.isRealTimeOccupancyAvailable()).isTrue();
        assertThat(parking.isFreeParkingOutOfHours()).isFalse();
        assertThat(parking.getParkingPaymentProcess()).containsExactly(
                ParkingPaymentProcessEnumeration.PAY_AT_EXIT_BOOTH_MANUAL_COLLECTION, ParkingPaymentProcessEnumeration.PAY_BY_MOBILE_DEVICE);
        assertThat(parking.getPaymentMethods()).containsExactly(PaymentMethodEnumeration.CASH, PaymentMethodEnumeration.CREDIT_CARD);
        assertThat(parking.getTypesOfPaymentMethod().getTypeOfPaymentMethodRef()).hasSize(1);
        assertThat(parking.getDefaultCurrency()).isEqualTo("EUR");
        assertThat(parking.getCurrenciesAccepted()).containsExactly("EUR", "CHF");
        assertThat(parking.getCardsAccepted()).containsExactly("CB", "VISA");
        assertThat(parking.getParkingReservation()).isEqualTo(ParkingReservationEnumeration.RESERVATION_ALLOWED);
        assertThat(parking.getBookingUrl()).isEqualTo("https://www.example.org/reservation");
        assertThat(parking.getPaymentByMobile().getPhoneNumberToPay()).isEqualTo("0102030405");
        assertThat(parking.getPaymentByMobile().getSupportPhoneNumber()).isEqualTo("0607080910");
        assertThat(parking.getPaymentByMobile().getPaymentUrl()).isEqualTo("https://www.example.org/paiement");
        assertThat(parking.getPaymentByMobile().getPaymentAppDownloadUrl()).isEqualTo("https://www.example.org/application");
        assertThat(parking.getPublicUse()).isEqualTo(PublicUseEnumeration.ALL);
        assertThat(parking.getCovered()).isEqualTo(CoveredEnumeration.COVERED);
        assertThat(parking.getAccessibilityAssessment().getMobilityImpairedAccess()).isEqualTo(LimitationStatusEnumeration.PARTIAL);
        assertThat(parking.getAccessibilityAssessment().getLimitations().getAccessibilityLimitation().getStepFreeAccess())
                .isEqualTo(LimitationStatusEnumeration.PARTIAL);
        assertThat(parking.getPlaceEquipments().getInstalledEquipmentRefOrInstalledEquipment()).hasSize(4);
        VehicleChargingEquipment exportedCharging = parking.getPlaceEquipments().getInstalledEquipmentRefOrInstalledEquipment().stream()
                .map(JAXBElement::getValue)
                .filter(VehicleChargingEquipment.class::isInstance)
                .map(VehicleChargingEquipment.class::cast)
                .findFirst().orElseThrow();
        assertThat(exportedCharging.isReservationRequired()).isTrue();
        assertThat(exportedCharging.getReservationUrl()).isEqualTo("https://www.example.org/recharge");
        assertThat(exportedCharging.getMaximumPower()).isEqualByComparingTo("22000");
        RefuellingEquipment exportedRefuelling = parking.getPlaceEquipments().getInstalledEquipmentRefOrInstalledEquipment().stream()
                .map(JAXBElement::getValue)
                .filter(RefuellingEquipment.class::isInstance)
                .map(RefuellingEquipment.class::cast)
                .findFirst().orElseThrow();
        assertThat(exportedRefuelling.getFuelType()).isEqualTo(FuelTypeEnumeration.LIQUID_GAS);

        PostalAddress postalAddress = parking.getPostalAddress();
        assertThat(postalAddress.getAddressLine1().getValue()).isEqualTo("12 rue Saint-Jean");
        assertThat(postalAddress.getAddressLine2().getValue()).isEqualTo("Entrée côté Saône");
        assertThat(postalAddress.getHouseNumber()).isEqualTo("12");
        assertThat(postalAddress.getBuildingName().getValue()).isEqualTo("Résidence Saint-Jean");
        assertThat(postalAddress.getStreet().getValue()).isEqualTo("rue Saint-Jean");
        assertThat(postalAddress.getTown().getValue()).isEqualTo("Lyon");
        assertThat(postalAddress.getSuburb().getValue()).isEqualTo("Vieux Lyon");
        assertThat(postalAddress.getPostCode()).isEqualTo("69005");
        assertThat(postalAddress.getPostCodeExtension()).isEqualTo("CEDEX 05");
        assertThat(postalAddress.getPostalRegion()).isEqualTo("69385");
        assertThat(postalAddress.getCountryRef().getRef()).isEqualTo(IanaCountryTldEnumeration.FR);
        assertThat(postalAddress.getCountryName().getValue()).isEqualTo("France");

        List<GeneralOrganisation> organisations = members.stream().map(JAXBElement::getValue)
                .filter(GeneralOrganisation.class::isInstance).map(GeneralOrganisation.class::cast).toList();
        assertThat(organisations).extracting(GeneralOrganisation::getCompanyNumber)
                .containsExactlyInAnyOrder("21690123100011", "44306184100047");
        GeneralOrganisation owner = organisations.stream().filter(o -> o.getCompanyNumber().equals("21690123100011")).findFirst().orElseThrow();
        assertThat(owner.getName().getValue()).isEqualTo("Métropole de Lyon");
        assertThat(owner.getOrganisationType()).containsExactly(OrganisationTypeEnumeration.AUTHORITY);
        GeneralOrganisation operator = organisations.stream().filter(o -> o.getCompanyNumber().equals("44306184100047")).findFirst().orElseThrow();
        assertThat(operator.getName().getValue()).isEqualTo("Lyon Parc Auto");
        assertThat(operator.getOrganisationType()).containsExactly(OrganisationTypeEnumeration.OPERATOR);
        assertThat(parking.getOrganisationRef().getValue().getRef()).isEqualTo(operator.getId());
        ResponsibilitySet responsibilitySet = members.stream().map(JAXBElement::getValue)
                .filter(ResponsibilitySet.class::isInstance).map(ResponsibilitySet.class::cast)
                .filter(rs -> rs.getId().equals(parking.getResponsibilitySetRef())).findFirst().orElseThrow();
        assertThat(responsibilitySet.getRoles().getResponsibilityRoleAssignment())
                .extracting(role -> role.getStakeholderRoleType().getFirst(), role -> role.getResponsibleOrganisationRef().getRef())
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(StakeholderRoleTypeEnumeration.ENTITY_LEGAL_OWNERSHIP, owner.getId()),
                        org.assertj.core.groups.Tuple.tuple(StakeholderRoleTypeEnumeration.OPERATION, operator.getId()),
                        org.assertj.core.groups.Tuple.tuple(StakeholderRoleTypeEnumeration.PLANNING, "NSR:Organisation:23690001200015"));
        var planningRole = responsibilitySet.getRoles().getResponsibilityRoleAssignment().stream()
                .filter(role -> role.getStakeholderRoleType().contains(StakeholderRoleTypeEnumeration.PLANNING)).findFirst().orElseThrow();
        assertThat(planningRole.getDataRoleType()).containsExactly(DataRoleTypeEnumeration.CREATES);
        assertThat(planningRole.getDescription().getValue()).isEqualTo("Planification de l'offre de stationnement");
        assertThat(planningRole.getTypeOfResponsibilityRoleRef().getRef()).isEqualTo("PROV1:TypeOfResponsibilityRole:delegation");
        assertThat(planningRole.getTypeOfResponsibilityRoleRef().getVersion()).isEqualTo("any");
        TypeOfResponsibilityRole delegation = members.stream().map(JAXBElement::getValue)
                .filter(TypeOfResponsibilityRole.class::isInstance).map(TypeOfResponsibilityRole.class::cast).findFirst().orElseThrow();
        assertThat(delegation.getId()).isEqualTo("PROV1:TypeOfResponsibilityRole:delegation");
        assertThat(delegation.getName().getValue()).isEqualTo("Délégation de service public");
        assertThat(delegation.getShortName().getValue()).isEqualTo("DSP");
        assertThat(delegation.getDescription().getValue()).isEqualTo("Contrat de délégation 2024-2034");
        assertThat(delegation.getPrivateCode().getValue()).isEqualTo("DSP-2024");
        var operationRole = responsibilitySet.getRoles().getResponsibilityRoleAssignment().stream()
                .filter(role -> role.getStakeholderRoleType().contains(StakeholderRoleTypeEnumeration.OPERATION)).findFirst().orElseThrow();
        assertThat(operationRole.getTypeOfResponsibilityRoleRef().getRef()).isEqualTo("FR:TypeOfResponsibilityRole:concession");
        assertThat(operationRole.getTypeOfResponsibilityRoleRef().getVersion()).isNull();
        assertThat(operationRole.getTypeOfResponsibilityRoleRef().getVersionRef()).isNotBlank();
        assertThat(operator.getContactDetails().getContactPerson().getValue()).isEqualTo("Service clients");
        assertThat(operator.getContactDetails().getEmail()).isEqualTo("contact@example.org");
        assertThat(operator.getContactDetails().getFurtherDetails().getValue()).isEqualTo("Du lundi au samedi");
        Authority region = members.stream().map(JAXBElement::getValue)
                .filter(Authority.class::isInstance).map(Authority.class::cast).findFirst().orElseThrow();
        assertThat(region.getCompanyNumber()).isEqualTo("23690001200015");
        assertThat(region.getShortName().getValue()).isEqualTo("RA");
        assertThat(region.getLegalName().getValue()).isEqualTo("Région Auvergne-Rhône-Alpes");
        assertThat(region.getContactDetails().getEmail()).isEqualTo("mobilite@example.org");
        assertThat(region.getOrganisationType()).containsExactly(OrganisationTypeEnumeration.AUTHORITY);

        assertThat(parking.getGated()).isEqualTo(GatedEnumeration.GATED_AREA);
        assertThat(parking.getLighting()).isEqualTo(LightingEnumeration.WELL_LIT);
        assertThat(parking.getImage()).isEqualTo("https://www.example.org/parkings/saint-jean.jpg");

        List<ValidityTrigger> triggers = parking.getValidityConditions().getValidityConditionRefOrValidBetweenOrValidityCondition_().stream()
                .filter(JAXBElement.class::isInstance).map(condition -> ((JAXBElement<?>) condition).getValue())
                .filter(ValidityTrigger.class::isInstance).map(ValidityTrigger.class::cast).toList();
        assertThat(triggers).hasSize(1);
        ValidityTrigger match = triggers.getFirst();
        assertThat(match.getName().getValue()).isEqualTo("Jour de match");
        assertThat(match.getDescription().getValue()).isEqualTo("Fermeture les soirs de match au stade");
        assertThat(match.getTriggerObjectRef().getRef()).isEqualTo("PublicEvent");
        assertThat(match.getPrivateCode().getValue()).isEqualTo("MATCH");

        TypeOfParking typeOfParking = members.stream().map(JAXBElement::getValue)
                .filter(TypeOfParking.class::isInstance).map(TypeOfParking.class::cast)
                .filter(top -> top.getId().equals(parking.getTypeOfParkingRef().getRef())).findFirst().orElseThrow();
        assertThat(typeOfParking.getName().getValue()).isEqualTo("Parc relais vélo");
        TransportType transportType = members.stream().map(JAXBElement::getValue)
                .filter(TransportType.class::isInstance).map(TransportType.class::cast).findFirst().orElseThrow();
        assertThat(transportType.getName().getValue()).isEqualTo("Véhicule GPL");

        Object firstCondition = parking.getValidityConditions().getValidityConditionRefOrValidBetweenOrValidityCondition_().getFirst();
        assertThat(firstCondition).isInstanceOf(ValidBetween.class);
        assertThat(((ValidBetween) firstCondition).getFromDate()).isEqualTo(LocalDateTime.of(2025, 6, 1, 0, 0));
        assertThat(((ValidBetween) firstCondition).getToDate()).isEqualTo(LocalDateTime.of(2030, 12, 31, 0, 0));
        List<AvailabilityCondition> conditions = availabilityConditions(parking);
        assertThat(conditions).hasSize(2);
        AvailabilityCondition opening = conditions.stream().filter(AvailabilityCondition::isIsAvailable).findFirst().orElseThrow();
        assertThat(opening.getFromDate()).isEqualTo(LocalDateTime.of(2026, 1, 1, 0, 0));
        assertThat(opening.getToDate()).isEqualTo(LocalDateTime.of(2027, 12, 31, 23, 59, 59));
        List<DayType> openingDayTypes = opening.getDayTypes().getDayTypeRefOrDayType_().stream().map(d -> (DayType) d.getValue()).toList();
        assertThat(openingDayTypes).hasSize(3);
        assertThat(openingDayTypes).anySatisfy(dayType -> {
            assertThat(dayType.getProperties().getPropertyOfDay().getFirst().getDaysOfWeek()).containsExactly(
                    DayOfWeekEnumeration.MONDAY, DayOfWeekEnumeration.TUESDAY, DayOfWeekEnumeration.WEDNESDAY,
                    DayOfWeekEnumeration.THURSDAY, DayOfWeekEnumeration.FRIDAY);
            assertThat(dayType.getTimebands().getTimebandRefOrTimeband()).hasSize(2);
            Timeband_VersionedChildStructure afternoon = (Timeband_VersionedChildStructure) dayType.getTimebands().getTimebandRefOrTimeband().get(1);
            assertThat(afternoon.getEndTime()).isEqualTo(LocalTime.MIDNIGHT);
            assertThat(afternoon.getDayOffset()).isEqualTo(BigInteger.ONE);
        });
        assertThat(openingDayTypes).anySatisfy(dayType -> {
            assertThat(dayType.getEarliestTime()).isEqualTo(LocalTime.of(9, 30));
            assertThat(dayType.getDayLength()).isEqualTo(DatatypeFactory.newDefaultInstance().newDuration("PT4H"));
        });
        AvailabilityCondition closing = conditions.stream().filter(c -> !c.isIsAvailable()).findFirst().orElseThrow();
        assertThat(closing.getWithConditionRef().getRef()).isEqualTo(match.getId());
        assertThat(closing.getDayTypes().getDayTypeRefOrDayType_()).hasSize(1);
        DayType holidays = (DayType) closing.getDayTypes().getDayTypeRefOrDayType_().getFirst().getValue();
        assertThat(holidays.getProperties().getPropertyOfDay()).hasSize(2);
        assertThat(holidays.getProperties().getPropertyOfDay().get(0).getHolidayTypes()).containsExactly(HolidayTypeEnumeration.NATIONAL_HOLIDAY);
        assertThat(holidays.getProperties().getPropertyOfDay().get(1).getDaysOfWeek()).containsExactly(DayOfWeekEnumeration.SUNDAY);
        assertThat(holidays.getProperties().getPropertyOfDay().get(1).getHolidayTypes()).containsExactly(HolidayTypeEnumeration.SCHOOL_DAY);
        PropertyOfDay marketSundays = holidays.getProperties().getPropertyOfDay().get(1);
        assertThat(marketSundays.getName().getValue()).isEqualTo("Dimanches de marché en été");
        assertThat(marketSundays.getWeeksOfMonth()).containsExactly("1", "3");
        assertThat(marketSundays.getMonthOfYear().getMonth()).isEqualTo(7);
        assertThat(marketSundays.getSeasons()).containsExactly(SeasonEnumeration.SUMMER);
        assertThat(marketSundays.getDayEvent()).isEqualTo(DayEventEnumeration.MARKET_DAY);
        assertThat(marketSundays.getCrowding()).isEqualTo(CrowdingEnumeration.BUSY);
        assertThat(openingDayTypes).filteredOn(dayType -> dayType.getName() != null && "Samedi".equals(dayType.getName().getValue())).hasSize(1);

        var properties = parking.getParkingProperties().getParkingProperties().getFirst();
        assertThat(properties.getParkingUserTypes()).containsExactly(ParkingUserEnumeration.ALL_USERS, ParkingUserEnumeration.REGISTERED_DISABLED);
        assertThat(properties.getParkingVehicleTypes()).containsExactly(ParkingVehicleEnumeration.CAR, ParkingVehicleEnumeration.OTHER);
        assertThat(properties.getVehicleTypes().getTransportTypeRef()).extracting(ref -> ref.getValue().getRef())
                .containsExactly(transportType.getId());
        assertThat(properties.getParkingStayList()).containsExactly(ParkingStayEnumeration.SHORT_STAY, ParkingStayEnumeration.LONG_TERM);
        assertThat(properties.getMaximumStay()).isEqualTo(DatatypeFactory.newDefaultInstance().newDuration("PT24H"));
        assertThat(properties.isSecureParking()).isFalse();
        assertThat(properties.getBayGeometry()).isEqualTo(BayGeometryEnumeration.ORTHOGONAL);
        assertThat(properties.getParkingVisibility()).isEqualTo(ParkingVisibilityEnumeration.DEMARCATED);
        List<ParkingCapacity> capacities = properties.getSpaces().getParkingCapacityRefOrParkingCapacity().stream()
                .map(ParkingCapacity.class::cast).toList();
        assertThat(capacities).hasSize(2);
        assertThat(capacities).anySatisfy(capacity -> {
            assertThat(capacity.getParkingVehicleType()).isEqualTo(ParkingVehicleEnumeration.CAR);
            assertThat(capacity.getParkingStayType()).isEqualTo(ParkingStayEnumeration.SHORT_STAY);
            assertThat(capacity.getNumberOfSpaces()).isEqualTo(BigInteger.valueOf(300));
            assertThat(capacity.getNumberOfSpacesWithRechargePoint()).isEqualTo(BigInteger.valueOf(12));
        });
        assertThat(capacities).anySatisfy(capacity -> {
            assertThat(capacity.getParkingStayType()).isEqualTo(ParkingStayEnumeration.LONG_TERM);
            assertThat(capacity.getTransportTypeRef().getValue().getRef()).isEqualTo(transportType.getId());
        });

        List<ParkingArea_VersionStructure> areas = parking.getParkingAreas().getParkingAreaRefOrParkingArea_().stream()
                .map(area -> (ParkingArea_VersionStructure) area.getValue()).toList();
        assertThat(areas).hasSize(3);
        assertThat(areas).filteredOn(VehiclePoolingParkingArea.class::isInstance).hasSize(1)
                .allSatisfy(area -> {
                    assertThat(area.getName().getValue()).isEqualTo("Covoiturage");
                    assertThat(area.getPublicUse()).isEqualTo(PublicUseEnumeration.PUBLIC_ONLY);
                    assertThat(area.getSiteRef().getRef()).isEqualTo(parking.getId());
                });
        assertThat(areas).filteredOn(VehicleSharingParkingArea.class::isInstance).hasSize(1)
                .allSatisfy(area -> {
                    assertThat(area.getMaximumHeight()).isEqualByComparingTo("2.1");
                    assertThat(area.getPublicUse()).isNull();
                });
        ParkingArea level0 = areas.stream().filter(ParkingArea.class::isInstance).map(ParkingArea.class::cast).findFirst().orElseThrow();
        assertThat(level0.getDescription().getValue()).isEqualTo("Places PMR et P+R");
        assertThat(level0.getPlaceTypes().getTypeOfPlaceRef()).extracting(TypeOfPlaceRefStructure::getRef).containsExactly("parkAndRide");
        assertThat(level0.getParkingPaymentCode()).isEqualTo("N0");
        assertThat(level0.getLabel().getValue()).isEqualTo("N0");
        assertThat(level0.getMaximumLength()).isEqualByComparingTo("5.5");
        assertThat(level0.getMaximumWidth()).isEqualByComparingTo("2.5");
        assertThat(level0.getMaximumWeight()).isEqualByComparingTo("3500");
        assertThat(level0.getAccessibilityAssessment().getMobilityImpairedAccess()).isEqualTo(LimitationStatusEnumeration.TRUE);
        assertThat(level0.getRest()).extracting(rest -> rest.getName().getLocalPart())
                .containsExactly("TotalCapacity", "NumberOfBaysWithRecharging", "parkingProperties", "bays");
        ParkingProperties_RelStructure areaProperties = (ParkingProperties_RelStructure) level0.getRest().get(2).getValue();
        assertThat(areaProperties.getParkingProperties().getFirst().getParkingUserTypes()).containsExactly(ParkingUserEnumeration.REGISTERED_DISABLED);
        ParkingBays_RelStructure bays = (ParkingBays_RelStructure) level0.getRest().get(3).getValue();
        ParkingBay bay = (ParkingBay) bays.getParkingBayRefOrParkingBay_().getFirst().getValue();
        assertThat(bay.getWidth()).isEqualByComparingTo("3.3");
        assertThat(bay.isRechargingAvailable()).isTrue();
        assertThat(bay.getSiteRef().getRef()).isEqualTo(parking.getId());
        assertThat(bay.getLighting()).isEqualTo(LightingEnumeration.WELL_LIT);
        assertThat(level0.getGated()).isEqualTo(GatedEnumeration.OPEN_AREA);
        assertThat(level0.getLighting()).isEqualTo(LightingEnumeration.POORLY_LIT);
        assertThat(level0.getImage()).isEqualTo("https://www.example.org/parkings/niveau0.jpg");

        ParkingEntranceForVehicles vehicleEntrance = (ParkingEntranceForVehicles) parking.getVehicleEntrances()
                .getParkingEntranceForVehiclesRefOrParkingEntranceForVehicles().getFirst();
        assertThat(vehicleEntrance.getName().getValue()).isEqualTo("Entrée principale");
        assertThat(vehicleEntrance.getEntranceType()).isEqualTo(EntranceEnumeration.GATE);
        assertThat(vehicleEntrance.getGated()).isEqualTo(GatedEnumeration.GATED_AREA);
        assertThat(vehicleEntrance.getLighting()).isEqualTo(LightingEnumeration.UNLIT);
        assertThat(vehicleEntrance.isIsExternal()).isTrue();
        assertThat(vehicleEntrance.isIsEntry()).isTrue();
        assertThat(vehicleEntrance.isIsExit()).isFalse();
        assertThat(vehicleEntrance.getWidth()).isEqualByComparingTo("3");
        assertThat(vehicleEntrance.getHeight()).isEqualByComparingTo("1.9");
        assertThat(vehicleEntrance.getAreas().getParkingAreaRef().getFirst().getValue().getRef()).isEqualTo(level0.getId());
        ParkingPassengerEntrance passengerEntrance = (ParkingPassengerEntrance) parking.getEntrances().getEntranceRefOrEntrance().getFirst().getValue();
        assertThat(passengerEntrance.getName().getValue()).isEqualTo("Accès piétons quai");
        assertThat(passengerEntrance.getDescription().getValue()).isEqualTo("Escalier et ascenseur");
        assertThat(passengerEntrance.getPublicCode()).isEqualTo("P1");
        assertThat(passengerEntrance.getEntranceType()).isEqualTo(EntranceEnumeration.DOOR);
        assertThat(passengerEntrance.getWidth()).isEqualByComparingTo("1.2");
        assertThat(passengerEntrance.getCentroid().getLocation().getLatitude()).isEqualByComparingTo("45.7626");
        assertThat(passengerEntrance.getSiteRef().getRef()).isEqualTo(parking.getId());

        Parking levelParking = exportedParking(members, "niveau1");
        assertThat(levelParking.getParentZoneRef().getRef()).isEqualTo(parking.getId());
        AvailabilityCondition levelOpening = availabilityConditions(levelParking).stream().filter(AvailabilityCondition::isIsAvailable).findFirst().orElseThrow();
        assertThat(levelOpening.getTimebands().getTimebandRefOrTimeband()).hasSize(1);
        AvailabilityCondition exceptionalClosing = availabilityConditions(levelParking).stream().filter(c -> !c.isIsAvailable()).findFirst().orElseThrow();
        List<OperatingDay> operatingDays = exceptionalClosing.getOperatingDays().getOperatingDayRefOrOperatingDay().stream()
                .map(OperatingDay.class::cast).toList();
        assertThat(operatingDays).extracting(OperatingDay::getCalendarDate)
                .containsExactly(LocalDateTime.of(2026, 12, 25, 0, 0), LocalDateTime.of(2026, 12, 31, 0, 0));
        assertThat(operatingDays.get(1).getEarliestTime()).isEqualTo(LocalTime.of(18, 0));
        assertThat(operatingDays.get(1).getDayLength()).isEqualTo(DatatypeFactory.newDefaultInstance().newDuration("PT6H"));
        assertThat(operatingDays.get(1).getName().getValue()).isEqualTo("Saint-Sylvestre");
        ValidityTrigger roadWorks = levelParking.getValidityConditions().getValidityConditionRefOrValidBetweenOrValidityCondition_().stream()
                .filter(JAXBElement.class::isInstance).map(condition -> ((JAXBElement<?>) condition).getValue())
                .filter(ValidityTrigger.class::isInstance).map(ValidityTrigger.class::cast).findFirst().orElseThrow();
        assertThat(roadWorks.getName().getValue()).isEqualTo("Travaux de voirie");
        assertThat(roadWorks.getTriggerObjectRef().getNameOfRefClass()).isEqualTo("MiscellaneousReason");
        assertThat(exceptionalClosing.getWithConditionRef().getRef()).isEqualTo(roadWorks.getId());
        assertThat(levelParking.isSecure()).isFalse();
        assertThat(levelParking.isOvernightParkingPermitted()).isFalse();
        assertThat(levelParking.isFreeParkingOutOfHours()).isFalse();
        assertThat(levelParking.getPublicUse()).isNull();
    }

    @Test
    void reimportOfExportedFileKeepsParkingsUnchanged() throws Exception {
        assertThat(runNetexParkingImport(RESOURCES_DIR + COMPLETE_FILE).getStatus()).isEqualTo(JobStatus.FINISHED);
        byte[] firstExport = exportParkings();

        Path exportedFile = Files.createTempFile("parkings_exportes", ".xml");
        try {
            Files.write(exportedFile, firstExport);
            Job reimport = runNetexParkingImport(exportedFile.toString());
            assertThat(reimport.getStatus()).isEqualTo(JobStatus.FINISHED);
            assertThat(reimport.getErrors()).isNullOrEmpty();
        } finally {
            Files.deleteIfExists(exportedFile);
        }

        List<JAXBElement<? extends EntityStructure>> firstMembers = members(publicationDeliveryUnmarshaller.unmarshal(new ByteArrayInputStream(firstExport)));
        List<JAXBElement<? extends EntityStructure>> secondMembers = members(publicationDeliveryUnmarshaller.unmarshal(new ByteArrayInputStream(exportParkings())));
        Parking first = exportedParking(firstMembers, "complet");
        Parking second = exportedParking(secondMembers, "complet");
        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(second.getShortName().getValue()).isEqualTo(first.getShortName().getValue());
        assertThat(second.getPaymentByMobile().getPaymentUrl()).isEqualTo(first.getPaymentByMobile().getPaymentUrl());
        assertThat(second.getParkingAreas().getParkingAreaRefOrParkingArea_()).hasSameSizeAs(first.getParkingAreas().getParkingAreaRefOrParkingArea_());
        assertThat(second.getEntrances().getEntranceRefOrEntrance()).hasSameSizeAs(first.getEntrances().getEntranceRefOrEntrance());
        assertThat(second.getOrganisationRef().getValue().getRef()).isEqualTo(first.getOrganisationRef().getValue().getRef());
        assertThat(second.getValidityConditions().getValidityConditionRefOrValidBetweenOrValidityCondition_())
                .hasSameSizeAs(first.getValidityConditions().getValidityConditionRefOrValidBetweenOrValidityCondition_());
    }

    @Test
    void reimportOfExportedFileKeepsAreaIdsAndReferences() throws Exception {
        assertThat(runNetexParkingImport(RESOURCES_DIR + COMPLETE_FILE).getStatus()).isEqualTo(JobStatus.FINISHED);
        List<String> areaIds = areaIds(COMPLETE_PARKING_ID);

        Path exportedFile = Files.createTempFile("parkings_exportes", ".xml");
        try {
            Files.write(exportedFile, exportParkings());
            assertThat(runNetexParkingImport(exportedFile.toString()).getStatus()).isEqualTo(JobStatus.FINISHED);
        } finally {
            Files.deleteIfExists(exportedFile);
        }

        assertThat(areaIds(COMPLETE_PARKING_ID)).containsExactlyInAnyOrderElementsOf(areaIds).noneMatch(id -> id.endsWith(":LOC"));
        transactionTemplate.executeWithoutResult(status -> assertThat(findImportedParking(COMPLETE_PARKING_ID).getVehicleEntrances())
                .extracting(org.rutebanken.tiamat.model.ParkingEntrance::getAreaRef).isNotEmpty().allMatch(areaIds::contains));
        assertEntranceRefersToExportedArea("complet");
    }

    @Test
    void newParkingDoesNotShareAreaOfAnotherParking() throws Exception {
        assertThat(runNetexParkingImport(RESOURCES_DIR + COMPLETE_FILE).getStatus()).isEqualTo(JobStatus.FINISHED);

        assertAreaOfAnotherParkingIsReplaced();
    }

    @Test
    void existingParkingDoesNotTakeAreaOfAnotherParking() throws Exception {
        assertThat(runNetexParkingImport(RESOURCES_DIR + COMPLETE_FILE).getStatus()).isEqualTo(JobStatus.FINISHED);
        assertThat(runNetexParkingImport(variantOfOtherParking("un", "45.862400", "niveau0", "PROV1:ParkingArea:autre:LOC")).getStatus()).isEqualTo(JobStatus.FINISHED);

        assertAreaOfAnotherParkingIsReplaced();
    }

    private void assertAreaOfAnotherParkingIsReplaced() throws Exception {
        List<String> areaIds = areaIds(COMPLETE_PARKING_ID);
        String sharedId = areaIds.getFirst();
        String file = variantOfOtherParking("un", "45.862400", "niveau0", sharedId + ":LOC");

        assertThat(runNetexParkingImport(file).getStatus()).isEqualTo(JobStatus.FINISHED);
        String ownId = areaIdByOriginalId("FR:69123:Parking:un:LOC", sharedId);
        assertThat(runNetexParkingImport(file).getStatus()).isEqualTo(JobStatus.FINISHED);

        assertThat(areaIdByOriginalId("FR:69123:Parking:un:LOC", sharedId)).isEqualTo(ownId).isNotEqualTo(sharedId);
        assertThat(areaIds(COMPLETE_PARKING_ID)).containsExactlyInAnyOrderElementsOf(areaIds);
        assertThat(parkingAreasRepository.findAll()).extracting(org.rutebanken.tiamat.model.ParkingArea::getNetexId).hasSize(6).doesNotHaveDuplicates();
        assertEntranceRefersToExportedArea("un");
    }

    private String areaIdByOriginalId(String parkingId, String originalId) {
        return transactionTemplate.execute(status -> findImportedParking(parkingId).getParkingAreas().stream()
                .filter(area -> area.getOriginalIds().contains(originalId))
                .findFirst().orElseThrow().getNetexId());
    }

    private void assertEntranceRefersToExportedArea(String producerCode) throws Exception {
        Parking exported = exportedParking(members(publicationDeliveryUnmarshaller.unmarshal(new ByteArrayInputStream(exportParkings()))), producerCode);
        var areaRef = exported.getVehicleEntrances().getParkingEntranceForVehiclesRefOrParkingEntranceForVehicles().stream()
                .map(entrance -> entrance instanceof JAXBElement<?> element ? element.getValue() : entrance)
                .map(ParkingEntranceForVehicles.class::cast)
                .findFirst().orElseThrow()
                .getAreas().getParkingAreaRef().getFirst().getValue();
        assertThat(exported.getParkingAreas().getParkingAreaRefOrParkingArea_()).extracting(JAXBElement::getValue)
                .filteredOn(area -> ((EntityInVersionStructure) area).getId().equals(areaRef.getRef()))
                .hasSize(1)
                .allSatisfy(area -> assertThat(areaRef.getVersion()).isEqualTo(((EntityInVersionStructure) area).getVersion()));
    }

    @Test
    void numberOfImportedAreaIsNotGivenToAnotherArea() throws Exception {
        assertThat(runNetexParkingImport(RESOURCES_DIR + COMPLETE_FILE).getStatus()).isEqualTo(JobStatus.FINISHED);
        // the two other areas of the imported parking take the next two numbers
        long importedNumber = areaIds(COMPLETE_PARKING_ID).stream().mapToLong(id -> Long.parseLong(id.split(":")[2])).max().orElseThrow() + 3;

        assertThat(runNetexParkingImport(variantOfOtherParking("un", "45.862400", "autopartage", "NSR:ParkingArea:" + importedNumber + ":LOC")).getStatus()).isEqualTo(JobStatus.FINISHED);
        assertThat(runNetexParkingImport(variantOfOtherParking("deux", "45.962400", "autopartage", "PROV1:ParkingArea:autre:LOC")).getStatus()).isEqualTo(JobStatus.FINISHED);

        assertThat(parkingAreasRepository.findAll()).extracting(area -> area.getNetexId().replace(":LOC", "")).doesNotHaveDuplicates();
        assertThat(areaIds("FR:69123:Parking:un:LOC")).contains("NSR:ParkingArea:" + importedNumber);
    }

    private static String variantOfOtherParking(String code, String latitude, String producerArea, String areaId) throws IOException {
        return variant(xml -> xml
                .replace("Parking:complet:LOC", "Parking:" + code + ":LOC")
                .replace("Parking Saint-Jean", "Parking " + code)
                .replace("45.762400", latitude)
                .replace("PROV1:ParkingArea:" + producerArea + ":LOC", areaId));
    }

    private List<String> areaIds(String parkingId) {
        return transactionTemplate.execute(status -> findImportedParking(parkingId).getParkingAreas().stream()
                .map(org.rutebanken.tiamat.model.ParkingArea::getNetexId).toList());
    }

    @Test
    void reimportKeepsEquipmentsOfAreasAbsentFromTheFile() throws Exception {
        // an accessibility assessment in the parking would hide the version conflict of the equipments
        java.util.function.UnaryOperator<String> withoutAssessments = xml -> xml.replaceAll("(?s)<AccessibilityAssessment .*?</AccessibilityAssessment>", "");
        Job firstImport = runNetexParkingImport(variant(xml -> withoutAssessments.apply(xml).replace("<ParkingPaymentCode>N0</ParkingPaymentCode>", """
                <placeEquipments id="PROV1:PlaceEquipments:niveau0">
                    <CycleStorageEquipment id="PROV1:CycleStorageEquipment:niveau0" version="1"><NumberOfSpaces>20</NumberOfSpaces></CycleStorageEquipment>
                </placeEquipments>
                <ParkingPaymentCode>N0</ParkingPaymentCode>""")));
        assertThat(firstImport.getStatus()).isEqualTo(JobStatus.FINISHED);
        String equipmentId = areaEquipmentId();

        String withoutAreas = variant(xml -> withoutAssessments.apply(xml)
                .replaceFirst("(?s)<parkingAreas>.*?</parkingAreas>", "")
                .replaceAll("(?s)<areas>.*?</areas>", ""));
        for (int i = 0; i < 2; i++) {
            Job reimport = runNetexParkingImport(withoutAreas);
            assertThat(reimport.getStatus()).isEqualTo(JobStatus.FINISHED);
            assertThat(reimport.getErrors()).isNullOrEmpty();
            assertThat(areaEquipmentId()).isEqualTo(equipmentId);
        }
    }

    @Test
    void parkingsDoNotShareEquipmentsHavingTheSameId() throws Exception {
        String file = variant(xml -> withAreaEquipment(xml, "NSR:CycleStorageEquipment:9001"));
        String otherFile = variant(xml -> withAreaEquipment(xml, "NSR:CycleStorageEquipment:9001")
                .replace("Parking:complet:LOC", "Parking:un:LOC")
                .replace("Parking Saint-Jean", "Parking un")
                .replace("45.762400", "45.862400"));

        for (String imported : List.of(file, otherFile, file, otherFile)) {
            Job job = runNetexParkingImport(imported);
            assertThat(job.getStatus()).isEqualTo(JobStatus.FINISHED);
            assertThat(job.getErrors()).isNullOrEmpty();
        }

        assertThat(areaEquipmentId("FR:69123:Parking:un:LOC")).isNotNull().isNotEqualTo(areaEquipmentId(COMPLETE_PARKING_ID));
    }

    private static String withAreaEquipment(String xml, String equipmentId) {
        return xml.replace("<ParkingPaymentCode>N0</ParkingPaymentCode>", """
                <placeEquipments id="PROV1:PlaceEquipments:niveau0">
                    <CycleStorageEquipment id="%s" version="1"><NumberOfSpaces>20</NumberOfSpaces></CycleStorageEquipment>
                </placeEquipments>
                <ParkingPaymentCode>N0</ParkingPaymentCode>""".formatted(equipmentId));
    }

    private String areaEquipmentId() {
        return areaEquipmentId(COMPLETE_PARKING_ID);
    }

    private String areaEquipmentId(String parkingId) {
        return transactionTemplate.execute(status -> findImportedParking(parkingId).getParkingAreas().stream()
                .filter(area -> area.getPlaceEquipments() != null)
                .findFirst().orElseThrow()
                .getPlaceEquipments().getInstalledEquipment().getFirst().getNetexId());
    }

    @Test
    void keepsParkingValidityUnlessImportUpdatesIt() throws Exception {
        assertThat(runNetexParkingImport(RESOURCES_DIR + COMPLETE_FILE).getStatus()).isEqualTo(JobStatus.FINISHED);

        Job withoutValidity = runNetexParkingImport(variant(xml -> removeBlock(xml, "<ValidBetween>", "</ValidBetween>", COMPLETE_PARKING_ID)));
        assertThat(withoutValidity.getStatus()).isEqualTo(JobStatus.FINISHED);
        transactionTemplate.executeWithoutResult(status ->
                assertThat(findImportedParking(COMPLETE_PARKING_ID).getValidBetween().getToDate())
                        .isEqualTo(LocalDateTime.of(2030, 12, 31, 0, 0).atZone(java.time.ZoneId.of("Europe/Paris")).toInstant()));

        Job withNewValidity = runNetexParkingImport(variant(xml -> xml.replace("<ToDate>2030-12-31T00:00:00</ToDate>", "<ToDate>2031-06-30T00:00:00</ToDate>")));
        assertThat(withNewValidity.getStatus()).isEqualTo(JobStatus.FINISHED);
        transactionTemplate.executeWithoutResult(status ->
                assertThat(findImportedParking(COMPLETE_PARKING_ID).getValidBetween().getToDate())
                        .isEqualTo(LocalDateTime.of(2031, 6, 30, 0, 0).atZone(java.time.ZoneId.of("Europe/Paris")).toInstant()));
    }

    @Test
    void reimportKeepsValuesAbsentFromTheFile() throws Exception {
        assertThat(runNetexParkingImport(RESOURCES_DIR + COMPLETE_FILE).getStatus()).isEqualTo(JobStatus.FINISHED);

        Job withoutOptionalValues = runNetexParkingImport(variant(xml -> xml
                .replace("<BookingUrl>https://www.example.org/reservation</BookingUrl>", "")
                .replace("<ShortName lang=\"fr\">P Saint-Jean</ShortName>", "")
                .replace("<AddressLine2>Entrée côté Saône</AddressLine2>", "")
                .replace("<Lighting>wellLit</Lighting>\n                    <AllAreasWheelchairAccessible>", "<AllAreasWheelchairAccessible>")));
        assertThat(withoutOptionalValues.getStatus()).isEqualTo(JobStatus.FINISHED);

        transactionTemplate.executeWithoutResult(status -> {
            var parking = findImportedParking(COMPLETE_PARKING_ID);
            assertThat(parking.getBookingUrl()).isEqualTo("https://www.example.org/reservation");
            assertThat(parking.getParkingShortName().getValue()).isEqualTo("P Saint-Jean");
            assertThat(parking.getPostalAddress().getAddressLine2()).isEqualTo("Entrée côté Saône");
            assertThat(parking.getLighting()).isEqualTo(org.rutebanken.tiamat.model.LightingEnumeration.WELL_LIT);
        });

        Job withNewValue = runNetexParkingImport(variant(xml -> xml
                .replace("<BookingUrl>https://www.example.org/reservation</BookingUrl>", "<BookingUrl>https://www.example.org/nouvelle-reservation</BookingUrl>")));
        assertThat(withNewValue.getStatus()).isEqualTo(JobStatus.FINISHED);
        transactionTemplate.executeWithoutResult(status ->
                assertThat(findImportedParking(COMPLETE_PARKING_ID).getBookingUrl()).isEqualTo("https://www.example.org/nouvelle-reservation"));
    }

    @Test
    void reportsInconsistentOpeningHours() throws IOException {
        Job job = runNetexParkingImport(variant(xml -> xml
                .replace("<DayLength>PT4H</DayLength>", "")
                .replace("<DayType id=\"PROV1:DayType:semaine\" version=\"1\">",
                        "<DayType id=\"PROV1:DayType:semaine\" version=\"1\"><EarliestTime>07:00:00</EarliestTime><DayLength>PT10H</DayLength>")));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrors()).extracting(JobError::getCode).containsExactly(
                AnalyzeImportErrorType.MISSING_DATA, AnalyzeImportErrorType.MISSING_DATA);
    }

    @Test
    void importsFrenchProfileFileWithCommonFrameBeforeParkingFrame() throws IOException {
        Job job = runNetexParkingImport(RESOURCES_DIR + FRENCH_PROFILE_FILE);

        assertThat(job.getStatus()).isEqualTo(JobStatus.FINISHED);
        assertThat(job.getErrors()).isNullOrEmpty();
        transactionTemplate.executeWithoutResult(status -> {
            var parking = findImportedParking(FRENCH_PROFILE_PARKING_ID);
            assertThat(parking.getName().getValue()).isEqualTo("P+R Beauséjour");
            assertThat(parking.getTotalCapacity()).isEqualTo(BigInteger.valueOf(97));
            assertThat(parking.getOwnerName()).isEqualTo("Nantes Métropole");
            assertThat(parking.getOperator()).isEqualTo("SEMITAN");
            assertThat(parking.getParkingVehicleTypes()).containsExactlyInAnyOrder(org.rutebanken.tiamat.model.ParkingVehicleEnumeration.CAR,
                    org.rutebanken.tiamat.model.ParkingVehicleEnumeration.CYCLE, org.rutebanken.tiamat.model.ParkingVehicleEnumeration.PEDAL_CYCLE);
            assertThat(parking.getParkingProperties().getFirst().getSpaces())
                    .extracting(space -> space.getParkingUserType().value() + "/" + space.getParkingVehicleType().value() + "/" + space.getNumberOfSpaces())
                    .containsExactlyInAnyOrder("allUsers/car/61", "impairedMobility/car/2", "allUsers/cycle/36");
            assertThat(parking.getAvailabilityConditions()).hasSize(1).allSatisfy(condition -> {
                assertThat(condition.isAvailable()).isTrue();
                assertThat(condition.getImportedId()).isEqualTo("FR:44109:AvailabilityCondition:AC0400001:LOC");
            });
        });
    }

    @Test
    void importsParkingsSharingTheSameAvailabilityCondition() throws IOException {
        Job job = runNetexParkingImport(variant(FRENCH_PROFILE_FILE, xml -> {
            String parking = xml.substring(xml.indexOf("<Parking id="), xml.indexOf("</Parking>") + "</Parking>".length());
            return xml.replace(parking, parking + parking.replace("04000", "05000")
                    .replace("AvailabilityCondition:AC0500001:LOC", "AvailabilityCondition:AC0400001:LOC")
                    .replace("3586", "3587")
                    .replace("47.23841351", "47.20841351"));
        }));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FINISHED);
        assertThat(job.getErrors()).isNullOrEmpty();
        transactionTemplate.executeWithoutResult(status -> {
            assertThat(findImportedParking(FRENCH_PROFILE_PARKING_ID).getAvailabilityConditions()).hasSize(1);
            assertThat(findImportedParking("FR:44109:Parking:0500001:LOC").getAvailabilityConditions()).hasSize(1);
        });
    }

    @Test
    void reimportsAndExportsFrenchProfileFile() throws Exception {
        assertThat(runNetexParkingImport(RESOURCES_DIR + FRENCH_PROFILE_FILE).getStatus()).isEqualTo(JobStatus.FINISHED);
        assertThat(runNetexParkingImport(RESOURCES_DIR + FRENCH_PROFILE_FILE).getStatus()).isEqualTo(JobStatus.FINISHED);

        String export = new String(exportParkings(), StandardCharsets.UTF_8);

        assertThat(export).contains("<ParkingUserType>impairedMobility</ParkingUserType>")
                .contains("<ParkingVehicleType>cycle</ParkingVehicleType>")
                .doesNotContain("version=\"-1\"");
    }

    @Test
    void ignoresGeneralFrameWithoutMembers() throws IOException {
        Job job = runNetexParkingImport(variant(FRENCH_PROFILE_FILE, xml -> xml.replaceFirst("<frames>",
                "<frames><GeneralFrame id=\"FR:44109:GeneralFrame:vide:LOC\" version=\"1\"/>")));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FINISHED);
        assertThat(job.getErrors()).isNullOrEmpty();
    }

    @Test
    void reportsNonNumericVersionOfComponents() throws IOException {
        Job job = runNetexParkingImport(variant(FRENCH_PROFILE_FILE, xml -> xml
                .replace("ParkingCapacity:PC0400001:LOC\" version=\"any\"", "ParkingCapacity:PC0400001:LOC\" version=\"1.0\"")
                .replace("CycleStorageEquipment:EQ0400001:LOC\" version=\"any\"", "CycleStorageEquipment:EQ0400001:LOC\" version=\"1.0\"")
                .replace("AccessibilityAssessment:0400001_ACC:LOC\" version=\"any\"", "AccessibilityAssessment:0400001_ACC:LOC\" version=\"1.0\"")));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrors()).hasSize(3).allSatisfy(error -> {
            assertThat(error.getCode()).isEqualTo(AnalyzeImportErrorType.INVALID_FORMAT_NUMBER);
            assertThat(error.getParams()).containsEntry("errorValue", "1.0").containsKey("line");
        });
        assertThat(job.getErrors()).extracting(error -> error.getParams().get("entityId") + " " + error.getParams().get("field")).containsExactlyInAnyOrder(
                "FR:44109:ParkingCapacity:PC0400001:LOC Version", "FR:44109:CycleStorageEquipment:EQ0400001:LOC Version",
                FRENCH_PROFILE_PARKING_ID + " AccessibilityAssessment/Version");
    }

    @Test
    void acceptsIdentifiersOfTheFrenchProfile() throws IOException {
        Job job = runNetexParkingImport(variant(xml -> xml
                .replace(COMPLETE_PARKING_ID, "FR:69123:Parking:complet:NM")
                .replace("<TypeOfFrameRef ref=\"FR:TypeOfFrame:NETEX_PARKING\"/>", "<TypeOfFrameRef ref=\"FR:TypeOfFrame:NETEX_PARKING:\"/>")));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FINISHED);
        assertThat(job.getErrors()).isNullOrEmpty();
        transactionTemplate.executeWithoutResult(status -> assertThat(findImportedParking("FR:69123:Parking:complet:NM")).isNotNull());
    }

    @Test
    void reportsIdentifiersAndInseeCodeOutsideTheFrenchProfile() throws IOException {
        Job job = runNetexParkingImport(variant(xml -> xml
                .replace("PROV1:ParkingArea:autopartage:LOC", "FR:69123:ParkingArea:autopartage:NM")
                .replace("<PostalRegion>69385</PostalRegion>\n                    </PostalAddress>\n                    <ParkingType>urbanParking</ParkingType>",
                        "<PostalRegion>6938</PostalRegion>\n                    </PostalAddress>\n                    <ParkingType>urbanParking</ParkingType>")));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrors()).extracting(JobError::getCode).containsExactlyInAnyOrder(
                AnalyzeImportErrorType.INVALID_FORMAT_ID, AnalyzeImportErrorType.INVALID_FORMAT_NUMBER);
        assertThat(job.getErrors()).anySatisfy(error -> assertThat(error.getParams())
                .containsEntry("entityId", "FR:69123:ParkingArea:autopartage:NM"));
        assertThat(job.getErrors()).anySatisfy(error -> assertThat(error.getParams())
                .containsEntry("entityId", LEVEL_PARKING_ID).containsEntry("errorValue", "6938"));
        assertThat(parkingRepository.count()).isZero();
    }

    @Test
    void reportsUnknownTypeOfResponsibilityRole() throws IOException {
        Job job = runNetexParkingImport(variant(xml -> xml
                .replace("<TypeOfResponsibilityRoleRef ref=\"PROV1:TypeOfResponsibilityRole:delegation\" version=\"1\"/>",
                        "<TypeOfResponsibilityRoleRef ref=\"PROV1:TypeOfResponsibilityRole:inconnu\"/>")));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrors()).extracting(JobError::getCode).containsExactly(AnalyzeImportErrorType.MISSING_DATA);
        assertThat(job.getErrors().getFirst().getParams()).containsEntry("entityId", "PROV1:ResponsibilitySet:parkings");
        assertThat(parkingRepository.count()).isZero();
    }

    @Test
    void reportsUnknownWithConditionRef() throws IOException {
        Job job = runNetexParkingImport(variant(xml -> xml
                .replace("<WithConditionRef ref=\"PROV1:ValidityTrigger:match\" version=\"1\"/>",
                        "<WithConditionRef ref=\"PROV1:ValidityTrigger:inconnu\"/>")));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrors()).extracting(JobError::getCode).containsExactly(AnalyzeImportErrorType.MISSING_DATA);
        assertThat(job.getErrors().getFirst().getParams()).containsEntry("entityId", COMPLETE_PARKING_ID);
        assertThat(parkingRepository.count()).isZero();
    }

    @Test
    void reportsInconsistentOperatingDays() throws IOException {
        Job job = runNetexParkingImport(variant(xml -> xml
                .replace("<OperatingDayRef ref=\"PROV1:OperatingDay:20261231\" version=\"1\"/>",
                        "<OperatingDayRef ref=\"PROV1:OperatingDay:inconnu\"/>")
                .replace("<IsAvailable>false</IsAvailable>\n                            <operatingDays>",
                        "<IsAvailable>false</IsAvailable>\n                            <dayTypes><DayTypeRef ref=\"PROV1:DayType:samedi\" version=\"1\"/></dayTypes>\n                            <operatingDays>")));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrors()).extracting(JobError::getCode).containsExactly(
                AnalyzeImportErrorType.MISSING_DATA, AnalyzeImportErrorType.MISSING_DATA);
        assertThat(parkingRepository.count()).isZero();
    }

    @Test
    void reportsMissingOpeningHoursAndPaymentMethods() throws IOException {
        Job job = runNetexParkingImport(variant(
                xml -> removeBlock(removeBlock(xml, "<validityConditions>", "</validityConditions>", LEVEL_PARKING_ID),
                        "<PaymentMethods>", "</PaymentMethods>", LEVEL_PARKING_ID)));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrors()).extracting(JobError::getCode).containsOnly(AnalyzeImportErrorType.MISSING_DATA);
        assertThat(job.getErrors()).extracting(error -> error.getParams().get("field"))
                .containsExactlyInAnyOrder("ValidityConditions", "PaymentMethods");
        assertThat(job.getErrors()).allSatisfy(error -> assertThat(error.getParams()).containsEntry("entityId", LEVEL_PARKING_ID));
        assertThat(parkingRepository.count()).isZero();
    }

    @Test
    void reportsInvalidAndMissingSiret() throws IOException {
        Job job = runNetexParkingImport(variant(xml -> xml
                .replace("<CompanyNumber>44306184100047</CompanyNumber>", "<CompanyNumber>443061841</CompanyNumber>")
                .replace("<CompanyNumber>21690123100011</CompanyNumber>", "")));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrors()).containsExactlyInAnyOrder(
                JobError.error(AnalyzeImportErrorType.INVALID_FORMAT_NUMBER)
                        .withParam("field", "CompanyNumber")
                        .withParam("entity", "GeneralOrganisation")
                        .withParam("entityId", "PROV1:Organisation:exploitant")
                        .withParam("line", "14")
                        .withParam("errorValue", "443061841"),
                JobError.error(AnalyzeImportErrorType.MISSING_DATA)
                        .withParam("field", "CompanyNumber")
                        .withParam("entity", "GeneralOrganisation")
                        .withParam("entityId", "PROV1:Organisation:proprietaire")
                        .withParam("line", "9"));
        assertThat(parkingRepository.count()).isZero();
    }

    @Test
    void reportsUnknownReferences() throws IOException {
        Job job = runNetexParkingImport(variant(xml -> xml
                .replace("responsibilitySetRef=\"PROV1:ResponsibilitySet:parkings\">\n                    <validityConditions>\n                        <AvailabilityCondition id=\"PROV1:AvailabilityCondition:niveau1\"",
                        "responsibilitySetRef=\"PROV1:ResponsibilitySet:inconnu\">\n                    <validityConditions>\n                        <AvailabilityCondition id=\"PROV1:AvailabilityCondition:niveau1\"")
                .replace("<TypeOfPaymentMethodRef ref=\"PROV1:TypeOfPaymentMethod:carteResident\" version=\"1\"/>",
                        "<TypeOfPaymentMethodRef ref=\"PROV1:TypeOfPaymentMethod:inconnu\" version=\"1\"/>")));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrors()).extracting(JobError::getCode).containsOnly(AnalyzeImportErrorType.MISSING_DATA);
        assertThat(job.getErrors()).extracting(error -> error.getParams().get("entityId"))
                .containsExactlyInAnyOrder(LEVEL_PARKING_ID, COMPLETE_PARKING_ID);
        assertThat(parkingRepository.count()).isZero();
    }

    @Test
    void acceptsExternalReferencesAndKeepsThem() throws Exception {
        Job job = runNetexParkingImport(variant(xml -> xml
                .replace("<TypeOfPaymentMethodRef ref=\"PROV1:TypeOfPaymentMethod:carteResident\" version=\"1\"/>",
                        "<TypeOfPaymentMethodRef ref=\"FR:TypeOfPaymentMethod:carteRegionale\" versionRef=\"1\"/>")));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FINISHED);
        Parking parking = exportedParking(members(publicationDeliveryUnmarshaller.unmarshal(new ByteArrayInputStream(exportParkings()))), "complet");
        TypeOfPaymentMethodRef ref = parking.getTypesOfPaymentMethod().getTypeOfPaymentMethodRef().getFirst();
        assertThat(ref.getRef()).isEqualTo("FR:TypeOfPaymentMethod:carteRegionale");
        assertThat(ref.getVersion()).isNull();
        assertThat(ref.getVersionRef()).isNotBlank();
    }

    @Test
    void reportsMissingRequiredDataOfComponents() throws IOException {
        Job job = runNetexParkingImport(variant(xml -> xml
                .replaceFirst("<IsAvailable>false</IsAvailable>", "")
                .replaceFirst("(?s)<spaces>\\s*<ParkingCapacity id=\"PROV1:ParkingCapacity:niveau0\".*?</spaces>", "")
                .replace("<Parking id=\"" + LEVEL_PARKING_ID + "\" version=\"1\"", "<Parking id=\"" + LEVEL_PARKING_ID + "\" version=\"1.0\"")
                .replace("<FuelType>liquidGas</FuelType>", "")));

        assertThat(job.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(job.getErrors()).extracting(JobError::getCode).containsExactlyInAnyOrder(
                AnalyzeImportErrorType.MISSING_DATA,
                AnalyzeImportErrorType.MISSING_DATA,
                AnalyzeImportErrorType.MISSING_DATA,
                AnalyzeImportErrorType.INVALID_FORMAT_NUMBER);
        assertThat(parkingRepository.count()).isZero();
    }

    private org.rutebanken.tiamat.model.Parking findImportedParking(String producerId) {
        String netexId = parkingRepository.findFirstByKeyValues("imported-id", java.util.Set.of(producerId));
        var parking = parkingRepository.findFirstByNetexIdOrderByVersionDesc(netexId != null ? netexId : producerId);
        assertThat(parking).as("parking importé %s", producerId).isNotNull();
        return parking;
    }

    private static List<AvailabilityCondition> availabilityConditions(Parking parking) {
        return parking.getValidityConditions().getValidityConditionRefOrValidBetweenOrValidityCondition_().stream()
                .filter(JAXBElement.class::isInstance)
                .map(condition -> ((JAXBElement<?>) condition).getValue())
                .filter(AvailabilityCondition.class::isInstance)
                .map(AvailabilityCondition.class::cast)
                .toList();
    }

    private static List<JAXBElement<? extends EntityStructure>> members(PublicationDeliveryStructure publicationDelivery) {
        GeneralFrame generalFrame = (GeneralFrame) publicationDelivery.getDataObjects().getCompositeFrameOrCommonFrame().getFirst().getValue();
        return generalFrame.getMembers().getGeneralFrameMemberOrDataManagedObjectOrEntity_Entity();
    }

    private static Parking exportedParking(List<JAXBElement<? extends EntityStructure>> members, String producerCode) {
        return members.stream().map(JAXBElement::getValue)
                .filter(Parking.class::isInstance).map(Parking.class::cast)
                .filter(parking -> parking.getKeyList() != null && parking.getKeyList().getKeyValue().stream()
                        .anyMatch(keyValue -> "imported-id".equals(keyValue.getKey()) && keyValue.getValue().contains(":Parking:" + producerCode + ":")))
                .findFirst().orElseThrow(() -> new AssertionError("parking " + producerCode + " absent de l'export"));
    }

    private byte[] exportParkings() throws Exception {
        Job job = new Job();
        job.setType(JobType.NETEX_PARKING);
        job.setAction(JobAction.EXPORT);
        job.setStatus(JobStatus.PROCESSING);
        job.setStarted(Instant.now());
        jobRepository.save(job);

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        streamingPublicationDelivery.streamParkings(outputStream, LocalDateTime.now(), job);
        return outputStream.toByteArray();
    }

    private static String variant(java.util.function.UnaryOperator<String> change) throws IOException {
        return variant(COMPLETE_FILE, change);
    }

    private static String variant(String fileName, java.util.function.UnaryOperator<String> change) throws IOException {
        String xml = Files.readString(Path.of(RESOURCES_DIR + fileName), StandardCharsets.UTF_8);
        String changed = change.apply(xml);
        assertThat(changed).as("la variante doit modifier le fichier").isNotEqualTo(xml);
        Path file = Files.createTempFile("parkings_variante", ".xml");
        file.toFile().deleteOnExit();
        Files.writeString(file, changed, StandardCharsets.UTF_8);
        return file.toString();
    }

    private static String removeBlock(String xml, String start, String end, String parkingId) {
        int parkingIndex = xml.indexOf("<Parking id=\"" + parkingId + "\"");
        int startIndex = xml.indexOf(start, parkingIndex);
        int endIndex = xml.indexOf(end, startIndex) + end.length();
        return xml.substring(0, startIndex) + xml.substring(endIndex);
    }

    private Job runNetexParkingImport(String filePath) throws IOException {
        Job job = new Job();
        job.setFileName(Path.of(filePath).getFileName().toString());
        job.setType(JobType.NETEX_PARKING);
        job.setAction(JobAction.IMPORT);
        job.setStatus(JobStatus.PROCESSING);
        job.setStarted(Instant.now());
        jobRepository.save(job);

        ExecutorService importService = Executors.newSingleThreadExecutor();
        try (InputStream inputStream = new FileInputStream(filePath)) {
            ImportJobWorker worker = importJobWorkerBuilder
                    .init(job)
                    .withInputStream(inputStream)
                    .build();
            importService.submit(worker);
        } finally {
            importService.shutdown();
        }

        await().atMost(Duration.ofSeconds(30))
                .until(() -> jobRepository.findById(job.getId())
                        .map(j -> j.getStatus() != JobStatus.PROCESSING)
                        .orElse(false));

        Job result = jobRepository.findById(job.getId()).orElseThrow();
        if (result.getStatus() == JobStatus.FAILED) {
            System.out.println("Import " + filePath + " en échec : " + result.getMessage() + " " + result.getErrors());
        }
        return result;
    }
}
