package org.rutebanken.tiamat.service.delete;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * Suppression en masse des parkings et des POI, en SQL natif.
 * <p>
 * Toutes les tables temporaires sont créées en {@code ON COMMIT DROP} : elles disparaissent au commit
 * comme au rollback, et sont recréées si elles existent déjà dans la transaction courante.
 */
@Service
public class DeleteService {

    private static final Logger logger = LoggerFactory.getLogger(DeleteService.class);

    /** Tables des objets parking, dans l'ordre de suppression (les enfants avant les parents). */
    private static final List<String> PARKING_TABLES = List.of("parking_bay", "parking_entrance", "parking_area", "parking");

    /** Tables des parkings dont le nom est construit dynamiquement : garde-fou contre une injection SQL. */
    private static final Set<String> ALLOWED_TABLES = Set.copyOf(PARKING_TABLES);

    /** Tables de liaison sans entité propre à supprimer, vidées entièrement. L'ordre respecte les clés étrangères. */
    private static final List<String> PARKING_SIMPLE_LINK_TABLES = List.of(
            "parking_parking_areas",
            "parking_adjacent_sites",
            "parking_parking_payment_methods",
            "parking_parking_payment_process",
            "parking_cards_accepted",
            "parking_type_of_payment_methods",
            "parking_parking_vehicle_types",
            "parking_transport_types",
            "parking_parking_properties",
            "parking_properties_spaces",
            "parking_properties_parking_vehicle_types",
            "parking_properties_parking_user_types"
    );

    /**
     * Entités propriétés et capacités, supprimées après les objets parking :
     * {@code parking_area.parking_properties_id} référence {@code parking_properties}.
     */
    private static final List<String> PARKING_PROPERTIES_TABLES = List.of("parking_properties", "parking_capacity");

    @PersistenceContext
    private EntityManager entityManager;

    @Transactional
    public void deleteAllPoi() {
        try {
            // Deleting value_items from point_of_interest_key_values if exists...
            Long countKeyValuesPoi = ((Long) entityManager.createNativeQuery("SELECT COUNT(*) FROM point_of_interest_key_values")
                    .getSingleResult());

            if (countKeyValuesPoi > 0) {
                entityManager.createNativeQuery("DELETE FROM value_items WHERE value_id IN (SELECT key_values_id FROM point_of_interest_key_values)")
                        .executeUpdate();
            }

            // Deleting value_items from point_of_interest_classification_key_values if exists...
            Long countKeyValuesClassification = ((Long) entityManager.createNativeQuery("SELECT COUNT(*) FROM point_of_interest_classification_key_values")
                    .getSingleResult());

            if (countKeyValuesClassification > 0) {
                entityManager.createNativeQuery("DELETE FROM value_items WHERE value_id IN (SELECT key_values_id FROM point_of_interest_classification_key_values)")
                        .executeUpdate();
            }

            entityManager.createNativeQuery(
                    "CREATE TEMP TABLE IF NOT EXISTS temp_poi_accessibility_assessment_ids AS " +
                            "SELECT accessibility_assessment_id FROM point_of_interest WHERE accessibility_assessment_id IS NOT NULL"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "CREATE TEMP TABLE IF NOT EXISTS temp_poi_limitation_ids AS " +
                            "SELECT limitations_id FROM accessibility_assessment_limitations " +
                            "WHERE accessibility_assessment_id IN (SELECT accessibility_assessment_id FROM temp_poi_accessibility_assessment_ids)"
            ).executeUpdate();

            entityManager.createNativeQuery(
                    "CREATE TEMP TABLE IF NOT EXISTS temp_poi_place_equipment_ids AS " +
                            "SELECT place_equipments_id FROM point_of_interest WHERE place_equipments_id IS NOT NULL"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "CREATE TEMP TABLE IF NOT EXISTS temp_poi_installed_equipment_ids AS " +
                            "SELECT installed_equipment_id FROM installed_equipment_version_structure_installed_equipment " +
                            "WHERE place_equipment_id IN (SELECT place_equipments_id FROM temp_poi_place_equipment_ids)"
            ).executeUpdate();

            entityManager.createNativeQuery(
                    "CREATE TEMP TABLE IF NOT EXISTS temp_poi_value_ids AS " +
                            "SELECT key_values_id FROM point_of_interest_key_values"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "CREATE TEMP TABLE IF NOT EXISTS temp_poi_alternative_name_ids AS " +
                            "SELECT alternative_names_id FROM point_of_interest_alternative_names"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "CREATE TEMP TABLE IF NOT EXISTS temp_poi_polygon_ids AS " +
                            "SELECT polygon_id FROM point_of_interest WHERE polygon_id IS NOT NULL"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "CREATE TEMP TABLE IF NOT EXISTS temp_poi_opening_hours_ids AS " +
                            "SELECT point_of_interest_opening_hours_id FROM point_of_interest WHERE point_of_interest_opening_hours_id IS NOT NULL"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "CREATE TEMP TABLE IF NOT EXISTS temp_poi_day_type_ids AS " +
                            "SELECT day_type_id FROM point_of_interest_opening_hours_day_type " +
                            "WHERE point_of_interest_opening_hours_id IN (SELECT point_of_interest_opening_hours_id FROM temp_poi_opening_hours_ids)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "CREATE TEMP TABLE IF NOT EXISTS temp_poi_time_band_ids AS " +
                            "SELECT time_band_id FROM day_type_time_band WHERE day_type_id IN (SELECT day_type_id FROM temp_poi_day_type_ids)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "CREATE TEMP TABLE IF NOT EXISTS temp_poi_equipment_place_ids AS " +
                            "SELECT equipment_places_id FROM point_of_interest_equipment_places"
            ).executeUpdate();

            // Truncating point_of_interest and related tables...
            entityManager.createNativeQuery("TRUNCATE TABLE point_of_interest CASCADE").executeUpdate();
            logger.info("Point of interests deleted successfully");

            entityManager.createNativeQuery(
                    "DELETE FROM accessibility_assessment_limitations " +
                            "WHERE accessibility_assessment_id IN (SELECT accessibility_assessment_id FROM temp_poi_accessibility_assessment_ids)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM accessibility_assessment " +
                            "WHERE id IN (SELECT accessibility_assessment_id FROM temp_poi_accessibility_assessment_ids)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM accessibility_limitation " +
                            "WHERE id IN (SELECT limitations_id FROM temp_poi_limitation_ids) " +
                            "AND NOT EXISTS (SELECT 1 FROM accessibility_assessment_limitations " +
                            "WHERE limitations_id = accessibility_limitation.id)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM installed_equipment_version_structure_installed_equipment " +
                            "WHERE place_equipment_id IN (SELECT place_equipments_id FROM temp_poi_place_equipment_ids)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM installed_equipment_version_structure ievs " +
                            "WHERE ievs.id IN (SELECT installed_equipment_id FROM temp_poi_installed_equipment_ids) " +
                            "AND NOT EXISTS (SELECT 1 FROM installed_equipment_version_structure_installed_equipment ie WHERE ie.installed_equipment_id = ievs.id)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM installed_equipment_version_structure ievs " +
                            "WHERE ievs.id IN (SELECT place_equipments_id FROM temp_poi_place_equipment_ids) " +
                            "AND NOT EXISTS (SELECT 1 FROM installed_equipment_version_structure_installed_equipment ie WHERE ie.place_equipment_id = ievs.id) " +
                            "AND NOT EXISTS (SELECT 1 FROM stop_place sp WHERE sp.place_equipments_id = ievs.id) " +
                            "AND NOT EXISTS (SELECT 1 FROM quay q WHERE q.place_equipments_id = ievs.id) " +
                            "AND NOT EXISTS (SELECT 1 FROM access_space a WHERE a.place_equipments_id = ievs.id) " +
                            "AND NOT EXISTS (SELECT 1 FROM boarding_position b WHERE b.place_equipments_id = ievs.id) " +
                            "AND NOT EXISTS (SELECT 1 FROM parking p WHERE p.place_equipments_id = ievs.id) " +
                            "AND NOT EXISTS (SELECT 1 FROM parking_area pa WHERE pa.place_equipments_id = ievs.id) " +
                            "AND NOT EXISTS (SELECT 1 FROM parking_bay pb WHERE pb.place_equipments_id = ievs.id) " +
                            "AND NOT EXISTS (SELECT 1 FROM parking_entrance pe WHERE pe.place_equipments_id = ievs.id)"
            ).executeUpdate();

            entityManager.createNativeQuery("DELETE FROM point_of_interest_adjacent_sites").executeUpdate();
            entityManager.createNativeQuery("DELETE FROM point_of_interest_equipment_places").executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM equipment_place WHERE id IN (SELECT equipment_places_id FROM temp_poi_equipment_place_ids)"
            ).executeUpdate();

            entityManager.createNativeQuery(
                    "DELETE FROM value WHERE id IN (SELECT key_values_id FROM temp_poi_value_ids)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM alternative_name WHERE id IN (SELECT alternative_names_id FROM temp_poi_alternative_name_ids)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM persistable_polygon WHERE id IN (SELECT polygon_id FROM temp_poi_polygon_ids)"
            ).executeUpdate();

            entityManager.createNativeQuery(
                    "DELETE FROM point_of_interest_opening_hours_day_type " +
                            "WHERE point_of_interest_opening_hours_id IN (SELECT point_of_interest_opening_hours_id FROM temp_poi_opening_hours_ids)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM point_of_interest_opening_hours " +
                            "WHERE id IN (SELECT point_of_interest_opening_hours_id FROM temp_poi_opening_hours_ids)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "CREATE TEMP TABLE IF NOT EXISTS temp_poi_unused_day_type_ids AS " +
                            "SELECT day_type_id FROM temp_poi_day_type_ids dt " +
                            "WHERE NOT EXISTS (SELECT 1 FROM point_of_interest_opening_hours_day_type o WHERE o.day_type_id = dt.day_type_id) " +
                            "AND NOT EXISTS (SELECT 1 FROM availability_condition_day_types a WHERE a.day_types_id = dt.day_type_id)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM day_type_time_band WHERE day_type_id IN (SELECT day_type_id FROM temp_poi_unused_day_type_ids)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM day_type_days_of_week WHERE day_type_id IN (SELECT day_type_id FROM temp_poi_unused_day_type_ids)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM day_type_holiday_types WHERE day_type_id IN (SELECT day_type_id FROM temp_poi_unused_day_type_ids)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM day_type WHERE id IN (SELECT day_type_id FROM temp_poi_unused_day_type_ids)"
            ).executeUpdate();
            entityManager.createNativeQuery(
                    "DELETE FROM time_band tb WHERE tb.id IN (SELECT time_band_id FROM temp_poi_time_band_ids) " +
                            "AND NOT EXISTS (SELECT 1 FROM day_type_time_band dttb WHERE dttb.time_band_id = tb.id)"
            ).executeUpdate();
            logger.info("Point of interests opening hours, alternative names, polygons and key values deleted successfully");

            for (String tempTable : List.of("temp_poi_value_ids", "temp_poi_alternative_name_ids", "temp_poi_polygon_ids",
                    "temp_poi_opening_hours_ids", "temp_poi_day_type_ids", "temp_poi_unused_day_type_ids",
                    "temp_poi_time_band_ids", "temp_poi_equipment_place_ids")) {
                entityManager.createNativeQuery("DROP TABLE IF EXISTS " + tempTable).executeUpdate();
            }
            entityManager.createNativeQuery("DROP TABLE IF EXISTS temp_poi_installed_equipment_ids").executeUpdate();
            entityManager.createNativeQuery("DROP TABLE IF EXISTS temp_poi_place_equipment_ids").executeUpdate();
            entityManager.createNativeQuery("DROP TABLE IF EXISTS temp_poi_limitation_ids").executeUpdate();
            entityManager.createNativeQuery("DROP TABLE IF EXISTS temp_poi_accessibility_assessment_ids").executeUpdate();
            logger.info("Point of interests accessibility assessments deleted successfully");
        } catch (Exception e) {
            logger.error("Error occurred: ", e);
            throw e;
        }
    }

    @Transactional
    public void deleteAllParkings() {
        logger.info("Deleting all parking data.");

        captureParkingIds();

        // 1. Check constraints (zones, places, entrées), leurs key values, nom et description
        exec("DELETE FROM parking_area_check_constraints");
        exec("DELETE FROM parking_bay_check_constraints");
        exec("DELETE FROM parking_entrance_check_constraints");
        exec("DELETE FROM check_constraint_key_values WHERE check_constraint_id IN (SELECT id FROM temp_check_constraint_ids)");
        exec("DELETE FROM value_items WHERE value_id IN (SELECT id FROM temp_check_constraint_value_ids)");
        exec("DELETE FROM value WHERE id IN (SELECT id FROM temp_check_constraint_value_ids)");
        exec("DELETE FROM check_constraint WHERE id IN (SELECT id FROM temp_check_constraint_ids)");
        exec("DELETE FROM multilingual_string_entity WHERE id IN (SELECT id FROM temp_check_constraint_string_ids)");

        // 2. Noms alternatifs, key values et equipment places de chaque objet parking
        for (String table : PARKING_TABLES) {
            deleteAlternativeNames(table);
            deleteKeyValues(table);
            deleteEquipmentPlaces(table);
        }

        // 3. Équipements installés des place equipments des parkings (s'ils ne sont pas partagés)
        exec("DELETE FROM installed_equipment_version_structure_installed_equipment " +
                "WHERE place_equipment_id IN (SELECT id FROM temp_place_equipment_ids)");
        exec("DELETE FROM installed_equipment_version_structure ievs " +
                "WHERE ievs.id IN (SELECT id FROM temp_installed_equipment_ids) " +
                "AND NOT EXISTS (SELECT 1 FROM installed_equipment_version_structure_installed_equipment ie " +
                "WHERE ie.installed_equipment_id = ievs.id)");

        // 4. Tables de liaison simples (paiement, propriétés, capacités...) ; les entités
        // parking_properties et parking_capacity sont supprimées à l'étape 6, après parking_area qui les référence
        PARKING_SIMPLE_LINK_TABLES.forEach(table -> exec("DELETE FROM " + table));

        // 5. Availability conditions, puis les day types et time bands qui ne servent plus
        exec("DELETE FROM availability_condition_day_types " +
                "WHERE availability_condition_id IN (SELECT id FROM temp_availability_condition_ids)");
        exec("DELETE FROM parking_availability_conditions");
        exec("DELETE FROM availability_condition WHERE id IN (SELECT id FROM temp_availability_condition_ids)");
        deleteUnusedDayTypesAndTimeBands("temp_parking_day_type_ids", "temp_parking_time_band_ids");

        // 6. Les objets parking eux-mêmes
        exec("DELETE FROM accessibility_assessment_limitations " +
                "WHERE accessibility_assessment_id IN (SELECT id FROM temp_accessibility_assessment_ids)");
        PARKING_TABLES.forEach(table -> exec("DELETE FROM " + table));
        PARKING_PROPERTIES_TABLES.forEach(table -> exec("DELETE FROM " + table));
        logger.debug("Deleted rows of {} and {}", PARKING_TABLES, PARKING_PROPERTIES_TABLES);

        // 7. Entités qui étaient référencées par les objets parking
        exec("DELETE FROM accessibility_assessment WHERE id IN (SELECT id FROM temp_accessibility_assessment_ids)");
        exec("DELETE FROM accessibility_limitation al " +
                "WHERE al.id IN (SELECT id FROM temp_limitation_ids) " +
                "AND NOT EXISTS (SELECT 1 FROM accessibility_assessment_limitations aal WHERE aal.limitations_id = al.id)");
        exec("DELETE FROM persistable_polygon WHERE id IN (SELECT id FROM temp_polygon_ids)");
        exec("DELETE FROM postal_address WHERE id IN (SELECT id FROM temp_postal_address_ids)");
        exec("DELETE FROM installed_equipment_version_structure ievs " +
                "WHERE ievs.id IN (SELECT id FROM temp_place_equipment_ids) " +
                "AND NOT EXISTS (SELECT 1 FROM installed_equipment_version_structure_installed_equipment ie WHERE ie.place_equipment_id = ievs.id) " +
                "AND NOT EXISTS (SELECT 1 FROM stop_place sp WHERE sp.place_equipments_id = ievs.id) " +
                "AND NOT EXISTS (SELECT 1 FROM quay q WHERE q.place_equipments_id = ievs.id) " +
                "AND NOT EXISTS (SELECT 1 FROM access_space a WHERE a.place_equipments_id = ievs.id) " +
                "AND NOT EXISTS (SELECT 1 FROM boarding_position b WHERE b.place_equipments_id = ievs.id) " +
                "AND NOT EXISTS (SELECT 1 FROM point_of_interest poi WHERE poi.place_equipments_id = ievs.id)");

        logger.info("All parking data successfully deleted.");
    }

    /** Récupère, avant toute suppression, les ids des entités référencées par les objets parking. */
    private void captureParkingIds() {
        createTempTable("temp_place_equipment_ids", unionOfColumn("place_equipments_id"));
        createTempTable("temp_installed_equipment_ids",
                "SELECT installed_equipment_id AS id FROM installed_equipment_version_structure_installed_equipment " +
                        "WHERE place_equipment_id IN (SELECT id FROM temp_place_equipment_ids)");
        createTempTable("temp_polygon_ids", unionOfColumn("polygon_id"));
        createTempTable("temp_postal_address_ids",
                "SELECT postal_address_id AS id FROM parking WHERE postal_address_id IS NOT NULL");

        createTempTable("temp_accessibility_assessment_ids", unionOfColumn("accessibility_assessment_id"));
        createTempTable("temp_limitation_ids",
                "SELECT limitations_id AS id FROM accessibility_assessment_limitations " +
                        "WHERE accessibility_assessment_id IN (SELECT id FROM temp_accessibility_assessment_ids)");

        createTempTable("temp_check_constraint_ids",
                "SELECT check_constraints_id AS id FROM parking_area_check_constraints " +
                        "UNION SELECT check_constraints_id FROM parking_bay_check_constraints " +
                        "UNION SELECT check_constraints_id FROM parking_entrance_check_constraints");
        createTempTable("temp_check_constraint_value_ids",
                "SELECT key_values_id AS id FROM check_constraint_key_values " +
                        "WHERE check_constraint_id IN (SELECT id FROM temp_check_constraint_ids)");

        createTempTable("temp_check_constraint_string_ids",
                "SELECT name_id AS id FROM check_constraint " +
                        "WHERE id IN (SELECT id FROM temp_check_constraint_ids) AND name_id IS NOT NULL " +
                        "UNION SELECT description_id FROM check_constraint " +
                        "WHERE id IN (SELECT id FROM temp_check_constraint_ids) AND description_id IS NOT NULL");

        createTempTable("temp_availability_condition_ids",
                "SELECT availability_conditions_id AS id FROM parking_availability_conditions");
        createTempTable("temp_parking_day_type_ids",
                "SELECT day_types_id AS day_type_id FROM availability_condition_day_types " +
                        "WHERE availability_condition_id IN (SELECT id FROM temp_availability_condition_ids)");
        createTempTable("temp_parking_time_band_ids",
                "SELECT time_band_id FROM day_type_time_band " +
                        "WHERE day_type_id IN (SELECT day_type_id FROM temp_parking_day_type_ids)");
    }

    /** {@code SELECT <column> AS id} sur toutes les tables d'objets parking, sans les valeurs nulles. */
    private static String unionOfColumn(String column) {
        return PARKING_TABLES.stream()
                .map(table -> "SELECT " + column + " AS id FROM " + table + " WHERE " + column + " IS NOT NULL")
                .reduce((a, b) -> a + " UNION " + b)
                .orElseThrow();
    }

    /**
     * Supprime les day types (avec leurs jours, types de vacances et time bands) qui ne sont plus utilisés,
     * ni par une availability condition ni par des horaires d'ouverture de POI.
     *
     * @param dayTypeIdsTable  table temporaire avec une colonne {@code day_type_id}
     * @param timeBandIdsTable table temporaire avec une colonne {@code time_band_id}
     */
    private void deleteUnusedDayTypesAndTimeBands(String dayTypeIdsTable, String timeBandIdsTable) {
        createTempTable("temp_unused_day_type_ids",
                "SELECT day_type_id FROM " + dayTypeIdsTable + " dt " +
                        "WHERE NOT EXISTS (SELECT 1 FROM point_of_interest_opening_hours_day_type o WHERE o.day_type_id = dt.day_type_id) " +
                        "AND NOT EXISTS (SELECT 1 FROM availability_condition_day_types a WHERE a.day_types_id = dt.day_type_id)");
        exec("DELETE FROM day_type_time_band WHERE day_type_id IN (SELECT day_type_id FROM temp_unused_day_type_ids)");
        exec("DELETE FROM day_type_days_of_week WHERE day_type_id IN (SELECT day_type_id FROM temp_unused_day_type_ids)");
        exec("DELETE FROM day_type_holiday_types WHERE day_type_id IN (SELECT day_type_id FROM temp_unused_day_type_ids)");
        exec("DELETE FROM day_type WHERE id IN (SELECT day_type_id FROM temp_unused_day_type_ids)");
        exec("DELETE FROM time_band tb WHERE tb.id IN (SELECT time_band_id FROM " + timeBandIdsTable + ") " +
                "AND NOT EXISTS (SELECT 1 FROM day_type_time_band dttb WHERE dttb.time_band_id = tb.id)");
    }

    /** Supprime la table {@code <table>_alternative_names} et les alternative_name qu'elle référence. */
    private void deleteAlternativeNames(String table) {
        String linkTable = checkAllowed(table) + "_alternative_names";
        createTempTable("temp_alternative_name_ids", "SELECT alternative_names_id AS id FROM " + linkTable);
        exec("DELETE FROM " + linkTable);
        exec("DELETE FROM alternative_name WHERE id IN (SELECT id FROM temp_alternative_name_ids)");
        logger.debug("Deleted alternative names linked through {}", linkTable);
    }

    /** Supprime la table {@code <table>_key_values} et les value / value_items qu'elle référence. */
    private void deleteKeyValues(String table) {
        String linkTable = checkAllowed(table) + "_key_values";
        createTempTable("temp_value_ids", "SELECT key_values_id AS id FROM " + linkTable);
        exec("DELETE FROM " + linkTable);
        exec("DELETE FROM value_items WHERE value_id IN (SELECT id FROM temp_value_ids)");
        exec("DELETE FROM value WHERE id IN (SELECT id FROM temp_value_ids)");
        logger.debug("Deleted key values linked through {}", linkTable);
    }

    /**
     * Supprime la table {@code <table>_equipment_places} et les equipment_place qu'elle référence,
     * avec leurs key values, leurs equipment_position et les key values de ces positions.
     */
    private void deleteEquipmentPlaces(String table) {
        String linkTable = checkAllowed(table) + "_equipment_places";

        // On récupère tous les ids avant toute suppression
        createTempTable("temp_ep_ids",
                "SELECT equipment_places_id AS id FROM " + linkTable);
        createTempTable("temp_epos_ids",
                "SELECT equipment_positions_id AS id FROM equipment_place_equipment_positions " +
                        "WHERE equipment_place_id IN (SELECT id FROM temp_ep_ids)");
        createTempTable("temp_ep_value_ids",
                "SELECT key_values_id AS id FROM equipment_place_key_values " +
                        "WHERE equipment_place_id IN (SELECT id FROM temp_ep_ids) " +
                        "UNION " +
                        "SELECT key_values_id FROM equipment_position_key_values " +
                        "WHERE equipment_position_id IN (SELECT id FROM temp_epos_ids)");

        // 1. Tables de liaison
        exec("DELETE FROM " + linkTable);
        exec("DELETE FROM equipment_place_key_values WHERE equipment_place_id IN (SELECT id FROM temp_ep_ids)");
        exec("DELETE FROM equipment_position_key_values WHERE equipment_position_id IN (SELECT id FROM temp_epos_ids)");
        exec("DELETE FROM equipment_place_equipment_positions WHERE equipment_place_id IN (SELECT id FROM temp_ep_ids)");

        // 2. Entités
        exec("DELETE FROM equipment_position WHERE id IN (SELECT id FROM temp_epos_ids)");
        exec("DELETE FROM equipment_place WHERE id IN (SELECT id FROM temp_ep_ids)");

        // 3. Key values : value_items avant value (FK value_items.value_id -> value.id)
        exec("DELETE FROM value_items WHERE value_id IN (SELECT id FROM temp_ep_value_ids)");
        exec("DELETE FROM value WHERE id IN (SELECT id FROM temp_ep_value_ids)");
        logger.debug("Deleted equipment places linked through {}", linkTable);
    }

    private void exec(String sql) {
        entityManager.createNativeQuery(sql).executeUpdate();
    }

    /** Table temporaire toujours recréée, et supprimée automatiquement au commit ou au rollback. */
    private void createTempTable(String name, String select) {
        exec("DROP TABLE IF EXISTS " + name);
        exec("CREATE TEMP TABLE " + name + " ON COMMIT DROP AS " + select);
    }

    private static String checkAllowed(String table) {
        if (!ALLOWED_TABLES.contains(table)) {
            throw new IllegalArgumentException("Table non autorisée: " + table);
        }
        return table;
    }
}
