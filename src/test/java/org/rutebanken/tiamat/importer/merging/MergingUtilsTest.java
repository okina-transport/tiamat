package org.rutebanken.tiamat.importer.merging;

import org.junit.jupiter.api.Test;
import org.rutebanken.tiamat.model.CycleStorageEquipment;
import org.rutebanken.tiamat.model.EmbeddableMultilingualString;
import org.rutebanken.tiamat.model.GeneralSign;
import org.rutebanken.tiamat.model.InstalledEquipment_VersionStructure;
import org.rutebanken.tiamat.model.PlaceEquipment;
import org.rutebanken.tiamat.model.PrivateCodeStructure;
import org.rutebanken.tiamat.model.ShelterEquipment;
import org.rutebanken.tiamat.model.VehicleChargingEquipment;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MergingUtilsTest {

    @Test
    void ignoresIdsVersionsOrderAndDecimalScale() {
        CycleStorageEquipment storedStorage = cycleStorage(3);
        storedStorage.setNetexId("NSR:CycleStorageEquipment:1");
        storedStorage.setVersion(4L);

        assertThat(MergingUtils.haveSameInstalledEquipments(
                equipments(storedStorage, charging("50.00"), sign("Sortie")),
                equipments(sign("Sortie"), charging("50"), cycleStorage(3)))).isTrue();
    }

    @Test
    void detectsChangedValue() {
        assertThat(MergingUtils.haveSameInstalledEquipments(equipments(cycleStorage(3)), equipments(cycleStorage(5)))).isFalse();
        assertThat(MergingUtils.haveSameInstalledEquipments(equipments(charging("50")), equipments(charging("22")))).isFalse();
        assertThat(MergingUtils.haveSameInstalledEquipments(equipments(sign("Sortie")), equipments(sign("Accueil")))).isFalse();
    }

    @Test
    void detectsAddedRemovedOrReplacedEquipment() {
        assertThat(MergingUtils.haveSameInstalledEquipments(equipments(cycleStorage(3)), equipments(cycleStorage(3), cycleStorage(3)))).isFalse();
        assertThat(MergingUtils.haveSameInstalledEquipments(equipments(cycleStorage(3)), equipments())).isFalse();
        assertThat(MergingUtils.haveSameInstalledEquipments(equipments(new CycleStorageEquipment()), equipments(new ShelterEquipment()))).isFalse();
    }

    private static PlaceEquipment equipments(InstalledEquipment_VersionStructure... equipments) {
        PlaceEquipment placeEquipment = new PlaceEquipment();
        placeEquipment.getInstalledEquipment().addAll(List.of(equipments));
        return placeEquipment;
    }

    private static CycleStorageEquipment cycleStorage(int spaces) {
        CycleStorageEquipment equipment = new CycleStorageEquipment();
        equipment.setNumberOfSpaces(BigInteger.valueOf(spaces));
        return equipment;
    }

    private static VehicleChargingEquipment charging(String maximumPower) {
        VehicleChargingEquipment equipment = new VehicleChargingEquipment();
        equipment.setMaximumPower(new BigDecimal(maximumPower));
        return equipment;
    }

    private static GeneralSign sign(String content) {
        GeneralSign sign = new GeneralSign();
        sign.setContent(new EmbeddableMultilingualString(content, "fr"));
        sign.setPrivateCode(new PrivateCodeStructure("code", "type"));
        return sign;
    }
}
