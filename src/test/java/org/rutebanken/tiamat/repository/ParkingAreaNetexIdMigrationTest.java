package org.rutebanken.tiamat.repository;

import org.junit.jupiter.api.Test;
import org.rutebanken.tiamat.TiamatIntegrationTest;
import org.rutebanken.tiamat.model.Parking;
import org.rutebanken.tiamat.model.ParkingArea;
import org.rutebanken.tiamat.model.ParkingEntrance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ParkingAreaNetexIdMigrationTest extends TiamatIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void removesLocSuffixAndRenumbersConflictingAreas() throws Exception {
        long conflicting = saveParking("NSR:Parking:1", 1L, "NSR:ParkingArea:9319:LOC", 4L);
        long conflictingNextVersion = saveParking("NSR:Parking:1", 2L, "NSR:ParkingArea:9319:LOC", 5L);
        long other = saveParking("NSR:Parking:2", 1L, "NSR:ParkingArea:9319", 1L);
        long alone = saveParking("NSR:Parking:3", 1L, "NSR:ParkingArea:9315:LOC", 4L);

        runMigration();

        assertAreaAndEntrance(conflicting, "NSR:ParkingArea:9320");
        assertAreaAndEntrance(conflictingNextVersion, "NSR:ParkingArea:9320");
        assertAreaAndEntrance(other, "NSR:ParkingArea:9319");
        assertAreaAndEntrance(alone, "NSR:ParkingArea:9315");
        assertThat(originalIds(conflicting)).containsExactly("NSR:ParkingArea:9319");
        assertThat(originalIds(conflictingNextVersion)).containsExactly("NSR:ParkingArea:9319");
        assertThat(originalIds(other)).isEmpty();
        assertThat(originalIds(alone)).isEmpty();
        assertThat(new JdbcTemplate(dataSource).queryForList("SELECT id_value FROM id_generator WHERE table_name = 'ParkingArea'", Long.class))
                .contains(9315L, 9319L, 9320L);
    }

    @Test
    void separatesAreasSharedByTwoParkings() throws Exception {
        long firstWithSuffix = saveParking("NSR:Parking:1", 1L, "NSR:ParkingArea:9401:LOC", 1L);
        long secondWithSuffix = saveParking("NSR:Parking:2", 1L, "NSR:ParkingArea:9401:LOC", 2L);
        long firstWithoutSuffix = saveParking("NSR:Parking:3", 1L, "NSR:ParkingArea:9402", 1L);
        long secondWithoutSuffix = saveParking("NSR:Parking:4", 1L, "NSR:ParkingArea:9402", 2L);

        runMigration();

        assertAreaAndEntrance(firstWithSuffix, "NSR:ParkingArea:9401");
        assertAreaAndEntrance(secondWithSuffix, "NSR:ParkingArea:9403");
        assertAreaAndEntrance(firstWithoutSuffix, "NSR:ParkingArea:9402");
        assertAreaAndEntrance(secondWithoutSuffix, "NSR:ParkingArea:9404");
        assertThat(originalIds(secondWithSuffix)).containsExactly("NSR:ParkingArea:9401");
        assertThat(originalIds(secondWithoutSuffix)).containsExactly("NSR:ParkingArea:9402");
    }

    @Test
    void addsPreviousIdToExistingOriginalIds() throws Exception {
        saveParking("NSR:Parking:1", 1L, "NSR:ParkingArea:9501", 1L);
        long renumbered = saveParking("NSR:Parking:2", 1L, "NSR:ParkingArea:9501:LOC", 1L, "PROV1:ParkingArea:a:LOC");

        runMigration();

        assertAreaAndEntrance(renumbered, "NSR:ParkingArea:9502");
        assertThat(originalIds(renumbered)).containsExactlyInAnyOrder("PROV1:ParkingArea:a:LOC", "NSR:ParkingArea:9501");
    }

    @Test
    void doesNotKeepPreviousIdWhenTheSameParkingStillUsesIt() throws Exception {
        long withoutSuffix = saveParking("NSR:Parking:1", 1L, "NSR:ParkingArea:9601", 1L);
        long withSuffix = saveParking("NSR:Parking:1", 2L, "NSR:ParkingArea:9601:LOC", 1L);

        runMigration();

        assertAreaAndEntrance(withoutSuffix, "NSR:ParkingArea:9601");
        assertAreaAndEntrance(withSuffix, "NSR:ParkingArea:9602");
        assertThat(originalIds(withSuffix)).isEmpty();
    }

    private void runMigration() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/migration/V105__parking_area_netex_id_without_loc.sql"));
            connection.commit();
        }
    }

    private List<String> originalIds(long parkingId) {
        return new JdbcTemplate(dataSource).queryForList("SELECT vi.items FROM parking_parking_areas ppa " +
                "JOIN parking_area_key_values kv ON kv.parking_area_id = ppa.parking_areas_id AND kv.key_values_key = 'imported-id' " +
                "JOIN value_items vi ON vi.value_id = kv.key_values_id WHERE ppa.parking_id = ?", String.class, parkingId);
    }

    private long saveParking(String parkingId, long parkingVersion, String areaId, long version, String... originalIds) {
        ParkingArea area = new ParkingArea();
        area.setNetexId(areaId);
        area.setVersion(version);
        if (originalIds.length > 0) {
            area.getOriginalIds().addAll(List.of(originalIds));
        }
        Parking parking = new Parking();
        parking.setNetexId(parkingId);
        parking.setVersion(parkingVersion);
        parking.setParkingAreas(new ArrayList<>(List.of(area)));
        parking.getVehicleEntrances().add(entrance(areaId));
        parking.getPassengerEntrances().add(entrance(areaId));
        return parkingRepository.save(parking).getId();
    }

    private static ParkingEntrance entrance(String areaId) {
        ParkingEntrance entrance = new ParkingEntrance();
        entrance.setAreaRef(areaId);
        return entrance;
    }

    private void assertAreaAndEntrance(long parkingId, String expectedAreaId) {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        assertThat(jdbcTemplate.queryForList("SELECT pa.netex_id FROM parking_area pa JOIN parking_parking_areas ppa ON ppa.parking_areas_id = pa.id WHERE ppa.parking_id = ?", String.class, parkingId))
                .containsExactly(expectedAreaId);
        assertThat(jdbcTemplate.queryForList("SELECT area_ref FROM parking_entrance WHERE ? IN (parking_id, passenger_parking_id)", String.class, parkingId))
                .containsExactly(expectedAreaId, expectedAreaId);
    }
}
