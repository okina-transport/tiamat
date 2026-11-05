package org.rutebanken.tiamat.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.jboss.logging.Logger;
import org.junit.jupiter.api.Test;
import org.rutebanken.tiamat.TiamatIntegrationTest;
import org.rutebanken.tiamat.model.*;
import org.rutebanken.tiamat.repository.*;
import org.rutebanken.tiamat.service.delete.DeleteService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;

import java.awt.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class DeleteServiceTest extends TiamatIntegrationTest {

    @Autowired
    private DeleteService deleteService;

    @Autowired
    private ParkingAreasRepository parkingAreasRepository;
    @Autowired
    private ParkingBaysRepository parkingBaysRepository;
    @Autowired
    private ParkingPlaceEquipmentsRepository parkingPlaceEquipmentsRepository;
    @Autowired
    private ParkingEntranceRepository parkingEntranceRepository;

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

    @PersistenceContext
    private EntityManager entityManager;

    private Logger logger = Logger.getLogger(DeleteServiceTest.class);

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

    private long count(String table) {
        return ((Number) entityManager.createNativeQuery("SELECT COUNT(*) FROM " + table).getSingleResult()).longValue();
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

        entityManager.flush();
        entityManager.clear();

        long positionsBefore = count("equipment_position");
        long positionKeyValuesBefore = count("equipment_position_key_values");
        long valuesBefore = count("value");
        long valueItemsBefore = count("value_items");
        assertThat(positionsBefore).isGreaterThanOrEqualTo(2);
        assertThat(positionKeyValuesBefore).isGreaterThanOrEqualTo(2);

        deleteService.deleteAllPoi();
        entityManager.flush();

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
        entityManager.flush();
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
        entityManager.flush();
        entityManager.createNativeQuery("INSERT INTO point_of_interest_adjacent_sites(point_of_interest_id) VALUES (:id)")
                .setParameter("id", poi.getId()).executeUpdate();

        Map<String, Long> withPoi = snapshot();
        // the test is only meaningful if the POI really populated every table deleteAllPoi() works on
        List<String> notPopulated = withPoi.keySet().stream()
                .filter(table -> withPoi.get(table) <= before.get(table)).toList();
        assertThat(notPopulated).isEmpty();

        deleteService.deleteAllPoi();
        entityManager.flush();
        assertThat(snapshot()).isEqualTo(before);

        // second call on empty POI tables must not fail nor change anything
        deleteService.deleteAllPoi();
        entityManager.flush();
        assertThat(snapshot()).isEqualTo(before);
    }

    private void newParking() {
        StopPlace stopPlace = stopPlaceRepository.saveAndFlush(new StopPlace());

        Parking parking = parkingRepository.save(new Parking());
        parking.setVersion(1L);
        parking.setParentSiteRef(new SiteRefStructure(stopPlace.getNetexId()));

        ParkingEntrance entrance = parkingEntranceRepository.save(new ParkingEntrance());
        entrance.getKeyValues().put("clé",new Value("valeur1","valeur2"));
        {
            AlternativeName name = new AlternativeName();
            name.setName(new EmbeddableMultilingualString("other name"));
            entrance.getAlternativeNames().add(name);
        }

        {
            ArrayList<EquipmentPlace> equipmentPlaces = new ArrayList<>();
            equipmentPlaces.add(new EquipmentPlace());
            entrance.setEquipmentPlaces(equipmentPlaces);
        }

        {
            ArrayList<CheckConstraint> constraints = new ArrayList<>();
            constraints.add(new CheckConstraint());
            entrance.setCheckConstraints(constraints);
        }

        parking.getVehicleEntrances().add(entrance);

        parking.getKeyValues().put("clé",new Value("valeur1","valeur2"));

        {
            AlternativeName name = new AlternativeName();
            name.setName(new EmbeddableMultilingualString("other name"));
            parking.getAlternativeNames().add(name);
        }

        {
            ArrayList<EquipmentPlace> equipmentPlaces = new ArrayList<>();
            equipmentPlaces.add(new EquipmentPlace());
            parking.setEquipmentPlaces(equipmentPlaces);
        }

        ArrayList<ParkingArea> areas = new ArrayList<>();

        ParkingArea area = parkingAreasRepository.save(new ParkingArea());
        area.getKeyValues().put("clé",new Value("valeur1","valeur2"));
        {
            AlternativeName name = new AlternativeName();
            name.setName(new EmbeddableMultilingualString("other name"));
            area.getAlternativeNames().add(name);
        }


        {
            ArrayList<CheckConstraint> constraints = new ArrayList<>();
            constraints.add(new CheckConstraint());
            area.setCheckConstraints(constraints);
        }

        {
            ArrayList<EquipmentPlace> equipmentPlaces = new ArrayList<>();
            equipmentPlaces.add(new EquipmentPlace());
            area.setEquipmentPlaces(equipmentPlaces);
        }

        ArrayList<ParkingBay> bays = new ArrayList<>();
        ParkingBay bay = parkingBaysRepository.save(new ParkingBay());
        bays.add(bay);
        bay.getKeyValues().put("clé",new Value("valeur1","valeur2"));
        {
            AlternativeName name = new AlternativeName();
            name.setName(new EmbeddableMultilingualString("other name"));
            bay.getAlternativeNames().add(name);
        }
        bay.setParkingArea(area);
        {
            ArrayList<EquipmentPlace> equipmentPlaces = new ArrayList<>();
            equipmentPlaces.add(new EquipmentPlace());
            bay.setEquipmentPlaces(equipmentPlaces);
        }

        {
            ArrayList<CheckConstraint> constraints = new ArrayList<>();
            constraints.add(new CheckConstraint());
            bay.setCheckConstraints(constraints);
        }
        area.setBays(bays);
        areas.add(area);

        parking.setParkingAreas(areas);

    }

    @Test
    @Transactional
    public void deleteAllParkings() throws Exception {
        for(int i=0; i<100;i++) {
            newParking();
        }


        assertThat(parkingRepository.findAll()).isNotEmpty();
        assertThat(parkingBaysRepository.findAll()).isNotEmpty();
        assertThat(parkingAreasRepository.findAll()).isNotEmpty();
        assertThat(parkingEntranceRepository.findAll()).isNotEmpty();

        deleteService.deleteAllParkings();

        assertThat(parkingRepository.findAll()).isEmpty();
        assertThat(parkingBaysRepository.findAll()).isEmpty();
        assertThat(parkingAreasRepository.findAll()).isEmpty();
        assertThat(parkingEntranceRepository.findAll()).isEmpty();
    }
}
