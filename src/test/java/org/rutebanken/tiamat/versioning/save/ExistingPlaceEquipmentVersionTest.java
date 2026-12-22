package org.rutebanken.tiamat.versioning.save;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.rutebanken.tiamat.TiamatIntegrationTest;
import org.rutebanken.tiamat.model.CycleStorageEquipment;
import org.rutebanken.tiamat.model.Parking;
import org.rutebanken.tiamat.model.ParkingArea;
import org.rutebanken.tiamat.model.ParkingBay;
import org.rutebanken.tiamat.model.ParkingEntrance;
import org.rutebanken.tiamat.model.PlaceEquipment;
import org.rutebanken.tiamat.model.PointOfInterest;
import org.rutebanken.tiamat.repository.ParkingPlaceEquipmentsRepository;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class ExistingPlaceEquipmentVersionTest extends TiamatIntegrationTest {

    @Autowired
    private ParkingPlaceEquipmentsRepository placeEquipmentsRepository;

    @Autowired
    private ParkingVersionedSaverService parkingVersionedSaverService;

    @Autowired
    private ParkingAreasVersionedSaverService parkingAreasVersionedSaverService;

    @Autowired
    private ParkingBaysVersionedSaverService parkingBaysVersionedSaverService;

    @Autowired
    private ParkingEntranceVersionedSaverService parkingEntranceVersionedSaverService;

    @Autowired
    private PointOfInterestVersionedSaverService pointOfInterestVersionedSaverService;

    private PlaceEquipment existing;

    @BeforeEach
    void saveExistingEquipment() {
        PlaceEquipment placeEquipment = new PlaceEquipment();
        placeEquipment.setVersion(2L);
        CycleStorageEquipment cycleStorage = new CycleStorageEquipment();
        cycleStorage.setVersion(2L);
        placeEquipment.getInstalledEquipment().add(cycleStorage);
        existing = placeEquipmentsRepository.save(placeEquipment);
    }

    @Test
    void parking() {
        Parking parking = new Parking();
        parking.setPlaceEquipments(importedEquipment(1L));

        assertNextVersion(parkingVersionedSaverService.saveNewVersion(parking).getPlaceEquipments());
    }

    @Test
    void parkingArea() {
        ParkingArea area = new ParkingArea();
        area.setPlaceEquipments(importedEquipment(2L));

        assertNextVersion(parkingAreasVersionedSaverService.saveNewVersion(area).getPlaceEquipments());
    }

    @Test
    void bayOfParkingArea() {
        ParkingBay bay = new ParkingBay();
        bay.setPlaceEquipments(importedEquipment(2L));
        ParkingArea area = new ParkingArea();
        area.getBays().add(bay);

        assertNextVersion(parkingAreasVersionedSaverService.saveNewVersion(area).getBays().getFirst().getPlaceEquipments());
    }

    @Test
    void areaOfNewParking() {
        ParkingArea area = new ParkingArea();
        area.setPlaceEquipments(importedEquipment(2L));
        Parking parking = new Parking();
        parking.setParkingAreas(new ArrayList<>(List.of(area)));

        assertNextVersion(parkingVersionedSaverService.saveNewVersion(parking).getParkingAreas().getFirst().getPlaceEquipments());
    }

    @Test
    void bayOfNewParking() {
        ParkingBay bay = new ParkingBay();
        bay.setPlaceEquipments(importedEquipment(2L));
        ParkingArea area = new ParkingArea();
        area.getBays().add(bay);
        Parking parking = new Parking();
        parking.setParkingAreas(new ArrayList<>(List.of(area)));

        assertNextVersion(parkingVersionedSaverService.saveNewVersion(parking).getParkingAreas().getFirst().getBays().getFirst().getPlaceEquipments());
    }

    @Test
    void entranceOfNewParking() {
        ParkingEntrance entrance = new ParkingEntrance();
        entrance.setPlaceEquipments(importedEquipment(2L));
        Parking parking = new Parking();
        parking.getVehicleEntrances().add(entrance);

        assertNextVersion(parkingVersionedSaverService.saveNewVersion(parking).getVehicleEntrances().getFirst().getPlaceEquipments());
    }

    @Test
    void parkingBay() {
        ParkingBay bay = new ParkingBay();
        bay.setPlaceEquipments(importedEquipment(2L));

        assertNextVersion(parkingBaysVersionedSaverService.saveNewVersion(bay).getPlaceEquipments());
    }

    @Test
    void parkingEntrance() {
        ParkingEntrance entrance = new ParkingEntrance();
        entrance.setPlaceEquipments(importedEquipment(2L));

        assertNextVersion(parkingEntranceVersionedSaverService.saveNewVersion(entrance).getPlaceEquipments());
    }

    @Test
    void pointOfInterest() {
        PointOfInterest poi = new PointOfInterest();
        poi.setPlaceEquipments(importedEquipment(2L));

        assertNextVersion(pointOfInterestVersionedSaverService.saveNewVersion(poi).getPlaceEquipments());
    }

    @Test
    void existingPointOfInterest() {
        PointOfInterest poi = new PointOfInterest();
        poi.setPlaceEquipments(importedEquipment(2L));
        PointOfInterest saved = pointOfInterestVersionedSaverService.saveNewVersion(poi);

        PointOfInterest nextVersion = new PointOfInterest();
        nextVersion.setNetexId(saved.getNetexId());
        nextVersion.setPlaceEquipments(importedEquipment(3L));

        assertNextVersion(pointOfInterestVersionedSaverService.saveNewVersion(nextVersion).getPlaceEquipments());
    }

    private PlaceEquipment importedEquipment(long version) {
        PlaceEquipment imported = new PlaceEquipment();
        imported.setNetexId(existing.getNetexId());
        imported.setVersion(version);
        CycleStorageEquipment cycleStorage = new CycleStorageEquipment();
        cycleStorage.setNetexId(existing.getInstalledEquipment().getFirst().getNetexId());
        cycleStorage.setVersion(version);
        imported.getInstalledEquipment().add(cycleStorage);
        return imported;
    }

    private void assertNextVersion(PlaceEquipment saved) {
        assertThat(saved.getNetexId()).isEqualTo(existing.getNetexId());
        assertThat(saved.getVersion()).isEqualTo(3L);
        assertThat(saved.getInstalledEquipment()).hasSize(1).allSatisfy(equipment -> {
            assertThat(equipment.getNetexId()).isEqualTo(existing.getInstalledEquipment().getFirst().getNetexId());
            assertThat(equipment.getVersion()).isEqualTo(3L);
        });
    }
}
