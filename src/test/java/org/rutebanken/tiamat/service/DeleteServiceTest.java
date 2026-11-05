package org.rutebanken.tiamat.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rutebanken.tiamat.TiamatIntegrationTest;
import org.rutebanken.tiamat.model.*;
import org.rutebanken.tiamat.netex.mapping.mapper.NetexIdMapper;
import org.rutebanken.tiamat.repository.*;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.rutebanken.tiamat.service.delete.DeleteService;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigInteger;
import java.time.LocalTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

class DeleteServiceTest extends TiamatIntegrationTest {

    /** Tables qui doivent revenir à leur état initial après deleteAllParkings. */
    private static final List<String> TRACKED_TABLES = List.of(
            "parking", "parking_area", "parking_bay", "parking_entrance",
            "parking_key_values", "parking_area_key_values", "parking_bay_key_values", "parking_entrance_key_values",
            "parking_equipment_places", "parking_area_equipment_places",
            "parking_bay_equipment_places", "parking_entrance_equipment_places",
            "parking_alternative_names", "parking_area_alternative_names",
            "parking_bay_alternative_names", "parking_entrance_alternative_names",
            "equipment_place", "equipment_place_key_values", "equipment_place_equipment_positions",
            "equipment_position", "equipment_position_key_values",
            "value", "value_items", "alternative_name",
            "accessibility_assessment", "persistable_polygon", "postal_address",
            "availability_condition", "parking_availability_conditions", "availability_condition_day_types",
            "day_type", "day_type_days_of_week", "day_type_time_band", "time_band",
            "check_constraint", "check_constraint_key_values", "multilingual_string_entity",
            "parking_area_check_constraints", "parking_bay_check_constraints", "parking_entrance_check_constraints",
            "parking_properties", "parking_capacity", "parking_parking_properties", "parking_properties_spaces",
            "parking_properties_parking_vehicle_types", "parking_properties_parking_user_types"
    );

    @Autowired
    private DeleteService deleteService;

    @PersistenceContext
    private EntityManager em;

    private Map<String, Long> baseline;


    @Autowired
    private PointOfInterestRepository pointOfInterestRepository;
    @Autowired
    private PointOfInterestClassificationRepository pointOfInterestClassificationRepository;
    @Autowired
    private PointOfInterestFacilitySetRepository pointOfInterestFacilitySetRepository;
    @Autowired
    private PointOfInterestOpeningHoursRepository pointOfInterestOpeningHoursRepository;
    @Autowired
    private AccessibilityAssessmentRepository accessibilityAssessmentRepository;
    @Autowired
    private AccessibilityLimitationRepository accessibilityLimitationRepository;

    @BeforeEach
    void captureBaseline() {
        baseline = countAll();
    }

    @Test
    void deleteAllParkings_removesEveryParkingRowAndLeavesNoOrphan() {
        for (int i = 0; i < 3; i++) {
            parkingRepository.saveAndFlush(fullParking(i));
        }
        assertThat(count("parking")).isEqualTo(baseline.get("parking") + 3);
        assertThat(count("equipment_position_key_values")).isGreaterThan(baseline.get("equipment_position_key_values"));

        deleteService.deleteAllParkings();

        assertThat(countAll()).isEqualTo(baseline);
    }

    @Test
    void deleteAllParkings_equipmentPlaceWithKeyValueItems() {
        ParkingArea area = new ParkingArea();
        ParkingBay bay = new ParkingBay();
        bay.setParkingArea(area);
        bay.setEquipmentPlaces(new ArrayList<>(List.of(equipmentPlaceWithKeyValue("PROV:EquipmentPlace:1"))));
        area.getBays().add(bay);

        Parking parking = minimalParking();
        parking.setParkingAreas(new ArrayList<>(List.of(area)));
        parkingRepository.saveAndFlush(parking);

        deleteService.deleteAllParkings();

        assertThat(countAll()).isEqualTo(baseline);
    }

    @Test
    void deleteAllParkings_equipmentPositionWithKeyValues() {
        ParkingArea area = new ParkingArea();
        ParkingBay bay = new ParkingBay();
        bay.setParkingArea(area);
        bay.setEquipmentPlaces(new ArrayList<>(List.of(equipmentPlaceWithPosition())));
        area.getBays().add(bay);

        Parking parking = minimalParking();
        parking.setParkingAreas(new ArrayList<>(List.of(area)));
        parkingRepository.saveAndFlush(parking);

        deleteService.deleteAllParkings();

        assertThat(countAll()).isEqualTo(baseline);
    }

    @Test
    void deleteAllParkings_equipmentPlacesOnParkingEntranceAndArea() {
        ParkingEntrance entrance = new ParkingEntrance();
        entrance.setEquipmentPlaces(new ArrayList<>(List.of(equipmentPlaceWithPosition())));

        ParkingArea area = new ParkingArea();
        area.setEquipmentPlaces(new ArrayList<>(List.of(equipmentPlaceWithPosition())));

        Parking parking = minimalParking();
        parking.setEquipmentPlaces(new ArrayList<>(List.of(equipmentPlaceWithPosition())));
        parking.getVehicleEntrances().add(entrance);
        parking.setParkingAreas(new ArrayList<>(List.of(area)));
        parkingRepository.saveAndFlush(parking);

        deleteService.deleteAllParkings();

        assertThat(countAll()).isEqualTo(baseline);
    }

    @Test
    void deleteAllParkings_parkingAreaWithParkingProperties() {
        // Cas de l'import CSV : la zone référence des ParkingProperties (parking_area.parking_properties_id)
        ParkingArea area = new ParkingArea();
        area.setParkingProperties(parkingProperties());

        Parking parking = minimalParking();
        parking.setParkingProperties(new ArrayList<>(List.of(parkingProperties())));
        parking.setParkingAreas(new ArrayList<>(List.of(area)));
        parkingRepository.saveAndFlush(parking);
        assertThat(count("parking_properties")).isEqualTo(baseline.get("parking_properties") + 2);
        assertThat(count("parking_capacity")).isEqualTo(baseline.get("parking_capacity") + 2);

        deleteService.deleteAllParkings();

        assertThat(countAll()).isEqualTo(baseline);
    }

    @Test
    void deleteAllParkings_doesNotTouchStopPlaceData() {
        StopPlace stopPlace = new StopPlace(new EmbeddableMultilingualString("Arrêt"));
        stopPlace.getKeyValues().put(NetexIdMapper.ORIGINAL_ID_KEY, new Value("PROV:StopPlace:1"));
        stopPlace.getAlternativeNames().add(alternativeName("autre nom"));
        stopPlace.setEquipmentPlaces(new ArrayList<>(List.of(equipmentPlaceWithPosition())));
        stopPlace = stopPlaceRepository.saveAndFlush(stopPlace);
        Map<String, Long> withStopPlace = countAll();

        parkingRepository.saveAndFlush(fullParking(0));
        deleteService.deleteAllParkings();

        assertThat(countAll()).isEqualTo(withStopPlace);
        StopPlace reloaded = stopPlaceRepository.findFirstByNetexIdOrderByVersionDescAndInitialize(stopPlace.getNetexId());
        assertThat(reloaded).isNotNull();
        assertThat(reloaded.getOriginalIds()).containsExactly("PROV:StopPlace:1");
    }

    @Test
    void deleteAllParkings_onEmptyDatabase_doesNothing() {
        deleteService.deleteAllParkings();
        assertThat(countAll()).isEqualTo(baseline);
    }

    private Parking fullParking(int i) {
        Parking parking = minimalParking();
        parking.getKeyValues().put(NetexIdMapper.ORIGINAL_ID_KEY, new Value("PROV:Parking:" + i));
        parking.getAlternativeNames().add(alternativeName("parking " + i));
        parking.setEquipmentPlaces(new ArrayList<>(List.of(equipmentPlaceWithPosition())));
        parking.setAccessibilityAssessment(new AccessibilityAssessment());
        parking.setPostalAddress(new PostalAddress());
        parking.getAvailabilityConditions().add(availabilityCondition());
        parking.setParkingProperties(new ArrayList<>(List.of(parkingProperties())));

        ParkingEntrance entrance = new ParkingEntrance();
        entrance.getKeyValues().put(NetexIdMapper.ORIGINAL_ID_KEY, new Value("PROV:ParkingEntrance:" + i));
        entrance.getAlternativeNames().add(alternativeName("entrée " + i));
        entrance.setEquipmentPlaces(new ArrayList<>(List.of(equipmentPlaceWithPosition())));
        entrance.setAccessibilityAssessment(new AccessibilityAssessment());
        entrance.setCheckConstraints(new ArrayList<>(List.of(checkConstraint("PROV:CheckConstraint:entrance:" + i))));
        parking.getVehicleEntrances().add(entrance);

        ParkingArea area = new ParkingArea();
        area.getKeyValues().put(NetexIdMapper.ORIGINAL_ID_KEY, new Value("PROV:ParkingArea:" + i));
        area.getAlternativeNames().add(alternativeName("zone " + i));
        area.setEquipmentPlaces(new ArrayList<>(List.of(equipmentPlaceWithPosition())));
        area.setCheckConstraints(new ArrayList<>(List.of(checkConstraint("PROV:CheckConstraint:area:" + i))));
        area.setParkingProperties(parkingProperties());

        ParkingBay bay = new ParkingBay();
        bay.getKeyValues().put(NetexIdMapper.ORIGINAL_ID_KEY, new Value("PROV:ParkingBay:" + i));
        bay.getAlternativeNames().add(alternativeName("place " + i));
        bay.setEquipmentPlaces(new ArrayList<>(List.of(equipmentPlaceWithPosition())));
        bay.setCheckConstraints(new ArrayList<>(List.of(checkConstraint("PROV:CheckConstraint:bay:" + i))));
        bay.setParkingArea(area);
        area.getBays().add(bay);

        parking.setParkingAreas(new ArrayList<>(List.of(area)));
        return parking;
    }

    private Parking minimalParking() {
        Parking parking = new Parking();
        parking.setName(new EmbeddableMultilingualString("parking"));
        parking.setVersion(1L);
        return parking;
    }

    private EquipmentPlace equipmentPlaceWithKeyValue(String importedId) {
        EquipmentPlace place = new EquipmentPlace();
        place.getKeyValues().put(NetexIdMapper.ORIGINAL_ID_KEY, new Value(importedId));
        return place;
    }

    private EquipmentPlace equipmentPlaceWithPosition() {
        EquipmentPlace place = equipmentPlaceWithKeyValue("PROV:EquipmentPlace:" + UUID.randomUUID());
        EquipmentPosition position = new EquipmentPosition();
        position.getKeyValues().put("clé", new Value("v1", "v2"));
        place.setEquipmentPositions(new ArrayList<>(List.of(position)));
        return place;
    }

    private ParkingProperties parkingProperties() {
        ParkingCapacity capacity = new ParkingCapacity();
        capacity.setParkingUserType(ParkingUserEnumeration.ALL_USERS);
        capacity.setParkingVehicleType(ParkingVehicleEnumeration.CAR);
        capacity.setNumberOfSpaces(BigInteger.TEN);

        ParkingProperties properties = new ParkingProperties();
        properties.getParkingUserTypes().add(ParkingUserEnumeration.ALL_USERS);
        properties.getParkingVehicleTypes().add(ParkingVehicleEnumeration.CAR);
        properties.setSpaces(new ArrayList<>(List.of(capacity)));
        return properties;
    }

    private AvailabilityCondition availabilityCondition() {
        AvailabilityCondition condition = new AvailabilityCondition();
        condition.setAvailable(true);
        DayType dayType = new DayType();
        dayType.setDaysOfWeek(new ArrayList<>(List.of(DayOfWeekEnumeration.MONDAY)));
        TimeBand timeBand = new TimeBand();
        timeBand.setStartTime(LocalTime.of(8, 0));
        timeBand.setEndTime(LocalTime.of(18, 0));
        dayType.setTimeBand(new HashSet<>(Set.of(timeBand)));
        condition.setDayTypes(new HashSet<>(Set.of(dayType)));
        return condition;
    }

    private CheckConstraint checkConstraint(String importedId) {
        CheckConstraint checkConstraint = new CheckConstraint();
        checkConstraint.setName(new MultilingualStringEntity("contrôle", "fr"));
        checkConstraint.getKeyValues().put(NetexIdMapper.ORIGINAL_ID_KEY, new Value(importedId));
        return checkConstraint;
    }

    private AlternativeName alternativeName(String name) {
        AlternativeName alternativeName = new AlternativeName();
        alternativeName.setName(new EmbeddableMultilingualString(name));
        return alternativeName;
    }

    private long count(String table) {
        return ((Number) em.createNativeQuery("SELECT count(*) FROM " + table).getSingleResult()).longValue();
    }


    private void newPOI() {
        PointOfInterest poi = pointOfInterestRepository.save(new PointOfInterest());

        poi.getAlternativeNames().add(new AlternativeName());

        EquipmentPlace equipmentPlace1 = new EquipmentPlace();
        EquipmentPlace equipmentPlace2 = new EquipmentPlace();
        poi.setEquipmentPlaces( List.of(equipmentPlace1,equipmentPlace2) );

        PointOfInterestFacilitySet pointOfInterestFacilitySet = pointOfInterestFacilitySetRepository.save(new PointOfInterestFacilitySet());
        poi.setPointOfInterestFacilitySet(pointOfInterestFacilitySet);

        PointOfInterestOpeningHours pointOfInterestOpeningHours = pointOfInterestOpeningHoursRepository.save(new PointOfInterestOpeningHours());
        poi.setPointOfInterestOpeningHours(pointOfInterestOpeningHours);

        PointOfInterestClassification pointOfInterestClassification1 = pointOfInterestClassificationRepository.save(new PointOfInterestClassification());
        PointOfInterestClassification pointOfInterestClassification2 = pointOfInterestClassificationRepository.save(new PointOfInterestClassification());
        pointOfInterestClassification2.setParent(pointOfInterestClassification1);
        poi.setClassifications( Set.of(pointOfInterestClassification1,pointOfInterestClassification2) );

        AccessibilityAssessment accessibilityAssessment = accessibilityAssessmentRepository.save(new AccessibilityAssessment());
        AccessibilityLimitation accessibilityLimitation1 = accessibilityLimitationRepository.save(new AccessibilityLimitation());
        AccessibilityLimitation accessibilityLimitation2 = accessibilityLimitationRepository.save(new AccessibilityLimitation());
        accessibilityAssessment.setLimitations( List.of(accessibilityLimitation1,accessibilityLimitation2) );
        poi.setAccessibilityAssessment(accessibilityAssessment);
    }

    @Test
    public void deleteAllPoi() throws Exception {
        for(int i=0; i<100;i++) {
            newPOI();
        }

        assertThat(pointOfInterestRepository.findAll()).isNotEmpty();
        assertThat(pointOfInterestClassificationRepository.findAll()).isNotEmpty();
        assertThat(pointOfInterestFacilitySetRepository.findAll()).isNotEmpty();
        assertThat(pointOfInterestOpeningHoursRepository.findAll()).isNotEmpty();

        deleteService.deleteAllPoi();

        assertThat(pointOfInterestRepository.findAll()).isEmpty();
        assertThat(pointOfInterestClassificationRepository.findAll()).isNotEmpty(); // classifications are kept to be reused
        assertThat(pointOfInterestFacilitySetRepository.findAll()).isEmpty();
        assertThat(pointOfInterestOpeningHoursRepository.findAll()).isEmpty();
    }


    private EquipmentPlace newEquipmentPlaceWithPositionHavingKeyValue(String key) {
        EquipmentPosition equipmentPosition = new EquipmentPosition();
        equipmentPosition.getKeyValues().put(key, new Value("valeur1", "valeur2"));

        EquipmentPlace equipmentPlace = new EquipmentPlace();
        equipmentPlace.getKeyValues().put(key, new Value("valeur1", "valeur2"));
        equipmentPlace.setEquipmentPositions(new ArrayList<>(List.of(equipmentPosition)));
        return equipmentPlace;
    }

    /**
     * equipment_position_key_values has a foreign key to equipment_position: deleting the positions of the POI
     * without deleting their key values first made the whole deleteAllPoi() fail and roll back.
     * The key values of positions owned by other objects (here a stop place) must be kept.
     */
    @Test
    @Transactional
    public void deleteAllPoiWithEquipmentPositionHavingKeyValues() {
        PointOfInterest poi = new PointOfInterest();
        poi.setEquipmentPlaces(new ArrayList<>(List.of(newEquipmentPlaceWithPositionHavingKeyValue("poiKey"))));
        pointOfInterestRepository.save(poi);

        StopPlace stopPlace = new StopPlace();
        stopPlace.setEquipmentPlaces(new ArrayList<>(List.of(newEquipmentPlaceWithPositionHavingKeyValue("stopPlaceKey"))));
        stopPlaceRepository.save(stopPlace);

        em.flush();
        em.clear();

        long positionsBefore = count("equipment_position");
        long positionKeyValuesBefore = count("equipment_position_key_values");
        long valuesBefore = count("value");
        long valueItemsBefore = count("value_items");
        assertThat(positionsBefore).isGreaterThanOrEqualTo(2);
        assertThat(positionKeyValuesBefore).isGreaterThanOrEqualTo(2);

        deleteService.deleteAllPoi();
        em.flush();

        assertThat(pointOfInterestRepository.findAll()).isEmpty();
        // only the POI's position and place key values (2 values, 4 value items) are gone
        assertThat(count("equipment_position")).isEqualTo(positionsBefore - 1);
        assertThat(count("equipment_position_key_values")).isEqualTo(positionKeyValuesBefore - 1);
        assertThat(count("value")).isEqualTo(valuesBefore - 2);
        assertThat(count("value_items")).isEqualTo(valueItemsBefore - 4);
        // the stop place's position still has its key value
        assertThat(count("equipment_position_key_values epkv JOIN value v ON v.id = epkv.key_values_id")).isGreaterThanOrEqualTo(1);
    }

    private static final List<String> TABLES_TOUCHED_BY_DELETE_ALL_POI = List.of(
            "point_of_interest", "point_of_interest_key_values", "point_of_interest_alternative_names",
            "point_of_interest_equipment_places", "point_of_interest_adjacent_sites", "point_of_interest_classifications",
            "point_of_interest_facility_set", "point_of_interest_opening_hours", "point_of_interest_opening_hours_day_type",
            "day_type", "day_type_days_of_week", "day_type_holiday_types", "day_type_time_band", "time_band",
            "equipment_place", "equipment_place_key_values", "equipment_place_equipment_positions", "equipment_position",
            "equipment_position_key_values", "installed_equipment_version_structure",
            "installed_equipment_version_structure_installed_equipment", "accessibility_assessment",
            "accessibility_assessment_limitations", "accessibility_limitation", "persistable_polygon",
            "alternative_name", "value", "value_items");

    private Map<String, Long> snapshot() {
        Map<String, Long> counts = new LinkedHashMap<>();
        TABLES_TOUCHED_BY_DELETE_ALL_POI.forEach(table -> counts.put(table, count(table)));
        return counts;
    }

    private org.locationtech.jts.geom.Polygon newPolygon() {
        GeometryFactory factory = new GeometryFactory();
        return factory.createPolygon(new Coordinate[]{
                new Coordinate(0, 0), new Coordinate(0, 1), new Coordinate(1, 1), new Coordinate(0, 0)});
    }

    private AccessibilityLimitation newLimitation(String netexId) {
        AccessibilityLimitation limitation = new AccessibilityLimitation();
        limitation.setNetexId(netexId);
        return accessibilityLimitationRepository.save(limitation);
    }

    private PlaceEquipment newPlaceEquipmentWithInstalledEquipment() {
        PlaceEquipment placeEquipment = new PlaceEquipment();
        placeEquipment.getInstalledEquipment().add(new ShelterEquipment());
        return placeEquipment;
    }

    /**
     * Every table related to a POI is populated, next to a stop place using the same shared tables.
     * After deleteAllPoi() the database must be exactly as it was before the POI existed:
     * no row left behind (orphan) and no row of the stop place removed.
     */
    @Test
    @Transactional
    public void deleteAllPoiWithAllRelatedDataLeavesNoOrphanAndKeepsOtherOwnersData() {
        PointOfInterestClassification classification = pointOfInterestClassificationRepository.save(new PointOfInterestClassification());

        StopPlace stopPlace = new StopPlace();
        stopPlace.getKeyValues().put("stopPlaceKey", new Value("valeur1", "valeur2"));
        stopPlace.setPolygon(newPolygon());
        stopPlace.setPlaceEquipments(newPlaceEquipmentWithInstalledEquipment());
        stopPlace.setEquipmentPlaces(new ArrayList<>(List.of(newEquipmentPlaceWithPositionHavingKeyValue("stopPlaceKey"))));
        AlternativeName stopPlaceName = new AlternativeName();
        stopPlaceName.setName(new EmbeddableMultilingualString("other name"));
        stopPlace.getAlternativeNames().add(stopPlaceName);
        AccessibilityAssessment stopPlaceAssessment = new AccessibilityAssessment();
        stopPlaceAssessment.setNetexId("TEST:AccessibilityAssessment:stopPlace");
        accessibilityAssessmentRepository.save(stopPlaceAssessment);
        stopPlaceAssessment.setLimitations(List.of(newLimitation("TEST:AccessibilityLimitation:1")));
        stopPlace.setAccessibilityAssessment(stopPlaceAssessment);
        stopPlaceRepository.save(stopPlace);
        em.flush();
        Map<String, Long> before = snapshot();

        PointOfInterest poi = new PointOfInterest();
        poi.getKeyValues().put("poiKey", new Value("valeur1", "valeur2"));
        poi.setPolygon(newPolygon());
        poi.setPlaceEquipments(newPlaceEquipmentWithInstalledEquipment());
        poi.setEquipmentPlaces(new ArrayList<>(List.of(newEquipmentPlaceWithPositionHavingKeyValue("poiKey"))));
        AlternativeName poiName = new AlternativeName();
        poiName.setName(new EmbeddableMultilingualString("other name"));
        poi.getAlternativeNames().add(poiName);
        poi.setClassifications(Set.of(classification));
        poi.setPointOfInterestFacilitySet(pointOfInterestFacilitySetRepository.save(new PointOfInterestFacilitySet()));

        TimeBand timeBand = new TimeBand();
        DayType dayType = new DayType();
        dayType.setDaysOfWeek(List.of(DayOfWeekEnumeration.MONDAY));
        dayType.setHolidayTypes(List.of(HolidayTypeEnumeration.ANY_DAY));
        dayType.setTimeBand(Set.of(timeBand));
        PointOfInterestOpeningHours openingHours = new PointOfInterestOpeningHours();
        openingHours.setDaysType(Set.of(dayType));
        poi.setPointOfInterestOpeningHours(pointOfInterestOpeningHoursRepository.save(openingHours));

        AccessibilityAssessment poiAssessment = new AccessibilityAssessment();
        poiAssessment.setNetexId("TEST:AccessibilityAssessment:poi");
        accessibilityAssessmentRepository.save(poiAssessment);
        poiAssessment.setLimitations(List.of(newLimitation("TEST:AccessibilityLimitation:2"),
                newLimitation("TEST:AccessibilityLimitation:3")));
        poi.setAccessibilityAssessment(poiAssessment);

        pointOfInterestRepository.save(poi);
        em.flush();
        em.createNativeQuery("INSERT INTO point_of_interest_adjacent_sites(point_of_interest_id) VALUES (:id)")
                .setParameter("id", poi.getId()).executeUpdate();

        Map<String, Long> withPoi = snapshot();
        // the test is only meaningful if the POI really populated every table deleteAllPoi() works on
        List<String> notPopulated = withPoi.keySet().stream()
                .filter(table -> withPoi.get(table) <= before.get(table)).toList();
        assertThat(notPopulated).isEmpty();

        deleteService.deleteAllPoi();
        em.flush();
        assertThat(snapshot()).isEqualTo(before);

        // second call on empty POI tables must not fail nor change anything
        deleteService.deleteAllPoi();
        em.flush();
        assertThat(snapshot()).isEqualTo(before);
    }
    /**
     * deleteAllParkings() puis deleteAllPoi() dans la même transaction : les tables temporaires de la première
     * (ON COMMIT DROP) existent encore pendant la seconde et ne doivent ni la faire échouer ni fausser ses résultats.
     */
    @Test
    @Transactional
    public void deleteAllParkingsThenDeleteAllPoiInSameTransaction() {
        Map<String, Long> before = snapshot();
        Map<String, Long> parkingBefore = countAll();

        Parking parking = fullParking(0);
        parkingRepository.save(parking);

        PointOfInterest poi = new PointOfInterest();
        poi.setPlaceEquipments(newPlaceEquipmentWithInstalledEquipment());
        poi.setEquipmentPlaces(new ArrayList<>(List.of(newEquipmentPlaceWithPositionHavingKeyValue("poiKey"))));
        pointOfInterestRepository.save(poi);
        em.flush();
        assertThat(snapshot()).isNotEqualTo(before);

        deleteService.deleteAllParkings();
        deleteService.deleteAllPoi();
        em.flush();

        assertThat(snapshot()).isEqualTo(before);
        assertThat(countAll()).isEqualTo(parkingBefore);
    }

    /** Un place equipment partagé avec un autre objet (ici une zone de parking) ne doit pas être touché par deleteAllPoi(). */
    @Test
    @Transactional
    public void deleteAllPoiKeepsPlaceEquipmentSharedWithAnotherOwner() {
        PointOfInterest poi = new PointOfInterest();
        poi.setPlaceEquipments(newPlaceEquipmentWithInstalledEquipment());
        pointOfInterestRepository.save(poi);
        Parking parking = minimalParking();
        parking.setParkingAreas(new ArrayList<>(List.of(new ParkingArea())));
        parkingRepository.save(parking);
        em.flush();
        em.createNativeQuery("UPDATE parking_area SET place_equipments_id = " +
                "(SELECT place_equipments_id FROM point_of_interest WHERE id = :id)").setParameter("id", poi.getId()).executeUpdate();
        long ievs = count("installed_equipment_version_structure");
        long links = count("installed_equipment_version_structure_installed_equipment");

        deleteService.deleteAllPoi();
        em.flush();

        assertThat(count("installed_equipment_version_structure")).isEqualTo(ievs);
        assertThat(count("installed_equipment_version_structure_installed_equipment")).isEqualTo(links);
    }

    private Map<String, Long> countAll() {
        Map<String, Long> counts = new LinkedHashMap<>();
        TRACKED_TABLES.forEach(t -> counts.put(t, count(t)));
        return counts;
    }
}
