package org.rutebanken.tiamat.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rutebanken.tiamat.TiamatIntegrationTest;
import org.rutebanken.tiamat.model.*;
import org.rutebanken.tiamat.netex.mapping.mapper.NetexIdMapper;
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

    private Map<String, Long> countAll() {
        Map<String, Long> counts = new LinkedHashMap<>();
        TRACKED_TABLES.forEach(t -> counts.put(t, count(t)));
        return counts;
    }
}
