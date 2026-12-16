-- Nettoyage des données orphelines laissées par l'ancien deleteAllParkings.
--
-- Prérequis : schéma en V101 ou plus (tables availability_condition_time_bands, availability_condition_operating_days
-- et day_type_additional_properties de V101, day_type_days_of_week et day_type_holiday_types de V99,
-- organisation_key_values de V97). Si une migration plus récente ajoute une table de référence,
-- le contrôle de schéma ci-dessous arrête le script.
--
-- A lancer avec : psql -v ON_ERROR_STOP=1 -f cleanup_orphan_parking_data.sql
--
-- Tout est fait dans une seule transaction : en cas d'erreur, rien n'est supprimé.
--
-- A LANCER PENDANT UNE FENETRE DE MAINTENANCE (imports et éditions arrêtés) : les index temporaires
-- posent un verrou SHARE sur quay, stop_place, point_of_interest, etc. jusqu'à la fin de la transaction,
-- ce qui bloque toutes les écritures sur ces tables pendant l'exécution du script.
--
-- Attention : les orphelins sont recherchés dans toute la base, quel que soit leur propriétaire d'origine
-- (parking, arrêt, quai, POI...) : value, persistable_polygon, check_constraint, alternative_name,
-- accessibility_assessment, equipment_place, availability_condition, day_type, time_band, parking_capacity.

BEGIN;

-- Masque les NOTICE "does not exist, skipping" des DROP ... IF EXISTS (les erreurs restent affichées).
SET LOCAL client_min_messages = warning;

-- ============================================================
-- Contrôle du schéma
-- ============================================================
-- Les orphelins sont détectés avec des listes de tables écrites en dur. Plusieurs de ces tables n'ont
-- pas de FK (ex. parking_bay.polygon_id, *_key_values.key_values_id) : si une table manque dans une
-- liste, la base ne bloquera pas la suppression d'une ligne encore utilisée.
-- On arrête donc le script si une colonne de référence ou une FK vers une table nettoyée
-- n'est pas connue du script.
DO $$
DECLARE
    unexpected text;
BEGIN
    WITH expected(table_name, column_name) AS (VALUES
        -- key values -> value
        ('access_space_key_values', 'key_values_id'),
        ('boarding_position_key_values', 'key_values_id'),
        ('check_constraint_key_values', 'key_values_id'),
        ('equipment_place_key_values', 'key_values_id'),
        ('equipment_position_key_values', 'key_values_id'),
        ('group_of_stop_places_key_values', 'key_values_id'),
        ('level_key_values', 'key_values_id'),
        ('organisation_key_values', 'key_values_id'),
        ('parking_key_values', 'key_values_id'),
        ('parking_area_key_values', 'key_values_id'),
        ('parking_bay_key_values', 'key_values_id'),
        ('parking_entrance_key_values', 'key_values_id'),
        ('passenger_capacity_key_values', 'key_values_id'),
        ('path_junction_key_values', 'key_values_id'),
        ('path_link_key_values', 'key_values_id'),
        ('point_of_interest_key_values', 'key_values_id'),
        ('point_of_interest_classification_key_values', 'key_values_id'),
        ('quay_key_values', 'key_values_id'),
        ('stop_place_key_values', 'key_values_id'),
        ('tariff_zone_key_values', 'key_values_id'),
        ('topographic_place_key_values', 'key_values_id'),
        ('transport_type_key_values', 'key_values_id'),
        ('type_of_payment_method_key_values', 'key_values_id'),
        ('value_items', 'value_id'),
        -- persistable_polygon
        ('access_space', 'polygon_id'),
        ('boarding_position', 'polygon_id'),
        ('equipment_place', 'polygon_id'),
        ('parking', 'polygon_id'),
        ('parking_area', 'polygon_id'),
        ('parking_bay', 'polygon_id'),
        ('parking_entrance', 'polygon_id'),
        ('point_of_interest', 'polygon_id'),
        ('quay', 'polygon_id'),
        ('stop_place', 'polygon_id'),
        ('tariff_zone', 'polygon_id'),
        ('topographic_place', 'polygon_id'),
        -- accessibility_assessment
        ('access_space', 'accessibility_assessment_id'),
        ('boarding_position', 'accessibility_assessment_id'),
        ('parking', 'accessibility_assessment_id'),
        ('parking_area', 'accessibility_assessment_id'),
        ('parking_bay', 'accessibility_assessment_id'),
        ('parking_entrance', 'accessibility_assessment_id'),
        ('point_of_interest', 'accessibility_assessment_id'),
        ('quay', 'accessibility_assessment_id'),
        ('stop_place', 'accessibility_assessment_id'),
        ('accessibility_assessment_limitations', 'accessibility_assessment_id'),
        ('accessibility_assessment_limitations', 'limitations_id'),
        -- alternative_name
        ('access_space_alternative_names', 'alternative_names_id'),
        ('boarding_position_alternative_names', 'alternative_names_id'),
        ('group_of_stop_places_alternative_names', 'alternative_names_id'),
        ('parking_alternative_names', 'alternative_names_id'),
        ('parking_area_alternative_names', 'alternative_names_id'),
        ('parking_bay_alternative_names', 'alternative_names_id'),
        ('parking_entrance_alternative_names', 'alternative_names_id'),
        ('point_of_interest_alternative_names', 'alternative_names_id'),
        ('quay_alternative_names', 'alternative_names_id'),
        ('stop_place_alternative_names', 'alternative_names_id'),
        -- equipment_place, equipment_position
        ('access_space_equipment_places', 'equipment_places_id'),
        ('boarding_position_equipment_places', 'equipment_places_id'),
        ('parking_equipment_places', 'equipment_places_id'),
        ('parking_area_equipment_places', 'equipment_places_id'),
        ('parking_bay_equipment_places', 'equipment_places_id'),
        ('parking_entrance_equipment_places', 'equipment_places_id'),
        ('point_of_interest_equipment_places', 'equipment_places_id'),
        ('quay_equipment_places', 'equipment_places_id'),
        ('stop_place_equipment_places', 'equipment_places_id'),
        ('equipment_place_key_values', 'equipment_place_id'),
        ('equipment_place_equipment_positions', 'equipment_place_id'),
        ('equipment_place_equipment_positions', 'equipment_positions_id'),
        ('equipment_position_key_values', 'equipment_position_id'),
        -- check_constraint
        ('access_space_check_constraints', 'check_constraints_id'),
        ('boarding_position_check_constraints', 'check_constraints_id'),
        ('parking_area_check_constraints', 'check_constraints_id'),
        ('parking_bay_check_constraints', 'check_constraints_id'),
        ('parking_entrance_check_constraints', 'check_constraints_id'),
        ('quay_check_constraints', 'check_constraints_id'),
        ('check_constraint_key_values', 'check_constraint_id'),
        -- availability_condition, day_type, time_band
        ('parking_availability_conditions', 'availability_conditions_id'),
        ('availability_condition_day_types', 'availability_condition_id'),
        ('availability_condition_day_types', 'day_types_id'),
        ('point_of_interest_opening_hours_day_type', 'day_type_id'),
        ('day_type_time_band', 'day_type_id'),
        ('day_type_time_band', 'time_band_id'),
        ('day_type_days_of_week', 'day_type_id'),
        ('day_type_holiday_types', 'day_type_id'),
        ('availability_condition_time_bands', 'availability_condition_id'),
        ('availability_condition_time_bands', 'time_bands_id'),
        ('availability_condition_operating_days', 'availability_condition_id'),
        ('day_type_additional_properties', 'day_type_id'),
        -- parking_capacity
        ('parking_properties_spaces', 'spaces_id')
    ),
    actual AS (
        -- colonnes de référence repérées par leur nom...
        SELECT c.table_name::text, c.column_name::text
        FROM information_schema.columns c
        WHERE c.table_schema = current_schema()
          AND c.column_name IN ('key_values_id', 'value_id', 'polygon_id', 'accessibility_assessment_id',
                                'limitations_id', 'alternative_names_id', 'equipment_places_id',
                                'equipment_place_id', 'equipment_positions_id', 'equipment_position_id',
                                'check_constraints_id', 'check_constraint_id', 'availability_conditions_id',
                                'availability_condition_id', 'day_types_id', 'day_type_id', 'time_band_id',
                                'spaces_id')
        UNION
        -- ... et FK vers une des tables nettoyées
        SELECT con.conrelid::regclass::text, a.attname::text
        FROM pg_constraint con
        JOIN pg_attribute a ON a.attrelid = con.conrelid AND a.attnum = ANY (con.conkey)
        WHERE con.contype = 'f'
          AND con.confrelid::regclass::text IN ('value', 'persistable_polygon', 'accessibility_assessment',
                                                'accessibility_limitation', 'alternative_name', 'equipment_place',
                                                'equipment_position', 'check_constraint', 'availability_condition',
                                                'day_type', 'time_band', 'parking_capacity')
    )
    SELECT string_agg(table_name || '.' || column_name, ', ' ORDER BY table_name, column_name)
    INTO unexpected
    FROM (SELECT * FROM actual EXCEPT SELECT * FROM expected) t;

    IF unexpected IS NOT NULL THEN
        RAISE EXCEPTION 'Références non prises en compte par le script : %. Mettre à jour le script avant de le lancer.', unexpected;
    END IF;
END $$;

-- ============================================================
-- Index temporaires
-- ============================================================
-- Colonnes de référence sans index : sans eux, chaque ligne supprimée déclenche un parcours complet
-- des tables qui la référencent (vérification des FK et des NOT EXISTS), soit plusieurs heures sur
-- une base de prod. Ils sont supprimés à la fin du script, le schéma n'est pas modifié.
-- accessibility_assessment
CREATE INDEX IF NOT EXISTS tmp_cleanup_quay_aa_idx ON quay (accessibility_assessment_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_stop_place_aa_idx ON stop_place (accessibility_assessment_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_access_space_aa_idx ON access_space (accessibility_assessment_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_boarding_position_aa_idx ON boarding_position (accessibility_assessment_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_aa_idx ON parking (accessibility_assessment_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_area_aa_idx ON parking_area (accessibility_assessment_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_bay_aa_idx ON parking_bay (accessibility_assessment_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_entrance_aa_idx ON parking_entrance (accessibility_assessment_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_poi_aa_idx ON point_of_interest (accessibility_assessment_id);
-- persistable_polygon
CREATE INDEX IF NOT EXISTS tmp_cleanup_quay_polygon_idx ON quay (polygon_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_stop_place_polygon_idx ON stop_place (polygon_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_access_space_polygon_idx ON access_space (polygon_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_boarding_position_polygon_idx ON boarding_position (polygon_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_equipment_place_polygon_idx ON equipment_place (polygon_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_polygon_idx ON parking (polygon_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_area_polygon_idx ON parking_area (polygon_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_bay_polygon_idx ON parking_bay (polygon_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_entrance_polygon_idx ON parking_entrance (polygon_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_poi_polygon_idx ON point_of_interest (polygon_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_tariff_zone_polygon_idx ON tariff_zone (polygon_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_topographic_place_polygon_idx ON topographic_place (polygon_id);
-- value
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_bay_kv_idx ON parking_bay_key_values (key_values_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_entrance_kv_idx ON parking_entrance_key_values (key_values_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_poi_kv_idx ON point_of_interest_key_values (key_values_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_poi_classification_kv_idx ON point_of_interest_classification_key_values (key_values_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_organisation_kv_idx ON organisation_key_values (key_values_id);
-- equipment_place
CREATE INDEX IF NOT EXISTS tmp_cleanup_ep_positions_ep_idx ON equipment_place_equipment_positions (equipment_place_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_bay_ep_idx ON parking_bay_equipment_places (equipment_places_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_entrance_ep_idx ON parking_entrance_equipment_places (equipment_places_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_poi_ep_idx ON point_of_interest_equipment_places (equipment_places_id);
-- alternative_name
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_bay_an_idx ON parking_bay_alternative_names (alternative_names_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_entrance_an_idx ON parking_entrance_alternative_names (alternative_names_id);
-- check_constraint
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_bay_cc_idx ON parking_bay_check_constraints (check_constraints_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_entrance_cc_idx ON parking_entrance_check_constraints (check_constraints_id);
-- availability_condition, day_type, time_band
CREATE INDEX IF NOT EXISTS tmp_cleanup_parking_ac_idx ON parking_availability_conditions (availability_conditions_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_ac_day_types_dt_idx ON availability_condition_day_types (day_types_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_poi_opening_hours_dt_idx ON point_of_interest_opening_hours_day_type (day_type_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_day_type_time_band_tb_idx ON day_type_time_band (time_band_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_day_type_days_of_week_idx ON day_type_days_of_week (day_type_id);
CREATE INDEX IF NOT EXISTS tmp_cleanup_day_type_holiday_types_idx ON day_type_holiday_types (day_type_id);

-- Les tables de liaison des key values (equipment_place, equipment_position, check_constraint) sont vidées
-- dans les sections suivantes ; les value et value_items correspondantes deviennent alors orphelines
-- et sont supprimées par la section "value", à la fin.

-- ============================================================
-- parking_capacity
-- ============================================================
DELETE FROM parking_capacity pc
WHERE NOT EXISTS (
    SELECT 1 FROM parking_properties_spaces WHERE spaces_id = pc.id
);

-- ============================================================
-- availability_condition
-- ============================================================
DROP TABLE IF EXISTS temp_availability_condition_ids;
CREATE TEMP TABLE temp_availability_condition_ids AS
SELECT id FROM availability_condition AS t
WHERE NOT EXISTS (
    SELECT 1 FROM parking_availability_conditions
    WHERE availability_conditions_id = t.id
);

-- Les day_types de ces conditions deviennent orphelins et sont traités dans la section suivante.
DELETE FROM availability_condition_day_types
WHERE availability_condition_id IN (SELECT id FROM temp_availability_condition_ids);

DELETE FROM availability_condition_time_bands
WHERE availability_condition_id IN (SELECT id FROM temp_availability_condition_ids);

DELETE FROM availability_condition_operating_days
WHERE availability_condition_id IN (SELECT id FROM temp_availability_condition_ids);

DELETE FROM availability_condition
WHERE id IN (SELECT id FROM temp_availability_condition_ids);

-- ============================================================
-- day_type, time_band
-- ============================================================
-- day_types qui ne sont plus utilisés ni par une condition, ni par un horaire de POI.
-- L'ancien deleteAllParkings supprimait les availability_condition sans leurs day_types :
-- ces day_types ne sont donc plus rattachés à rien et doivent être recherchés dans toute la table.
DROP TABLE IF EXISTS temp_unused_day_type_ids;
CREATE TEMP TABLE temp_unused_day_type_ids AS
SELECT id FROM day_type AS dt
WHERE NOT EXISTS (
    SELECT 1 FROM availability_condition_day_types a
    WHERE a.day_types_id = dt.id
)
  AND NOT EXISTS (
    SELECT 1 FROM point_of_interest_opening_hours_day_type o
    WHERE o.day_type_id = dt.id
);

DELETE FROM day_type_time_band
WHERE day_type_id IN (SELECT id FROM temp_unused_day_type_ids);

DELETE FROM day_type_days_of_week
WHERE day_type_id IN (SELECT id FROM temp_unused_day_type_ids);

DELETE FROM day_type_holiday_types
WHERE day_type_id IN (SELECT id FROM temp_unused_day_type_ids);

DELETE FROM day_type_additional_properties
WHERE day_type_id IN (SELECT id FROM temp_unused_day_type_ids);

DELETE FROM day_type
WHERE id IN (SELECT id FROM temp_unused_day_type_ids);

DELETE FROM time_band tb
WHERE NOT EXISTS (
    SELECT 1 FROM day_type_time_band d
    WHERE d.time_band_id = tb.id
)
  AND NOT EXISTS (
    SELECT 1 FROM availability_condition_time_bands a
    WHERE a.time_bands_id = tb.id
);

-- ============================================================
-- equipment_place, equipment_position
-- ============================================================
DROP TABLE IF EXISTS temp_equipment_place_ids;
CREATE TEMP TABLE temp_equipment_place_ids AS
SELECT id FROM equipment_place t
WHERE
    NOT EXISTS (
        SELECT 1 FROM access_space_equipment_places
        WHERE equipment_places_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM quay_equipment_places
        WHERE equipment_places_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_equipment_places
        WHERE equipment_places_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM boarding_position_equipment_places
        WHERE equipment_places_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_area_equipment_places
        WHERE equipment_places_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM stop_place_equipment_places
        WHERE equipment_places_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_bay_equipment_places
        WHERE equipment_places_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_entrance_equipment_places
        WHERE equipment_places_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM point_of_interest_equipment_places
        WHERE equipment_places_id = t.id
    );

-- equipment_place_equipment_positions.equipment_positions_id est unique : une position n'appartient
-- qu'à un seul equipment_place, on peut donc supprimer toutes les positions des equipment_place orphelins.
DROP TABLE IF EXISTS temp_equipment_position_ids;
CREATE TEMP TABLE temp_equipment_position_ids AS
SELECT equipment_positions_id AS id FROM equipment_place_equipment_positions
WHERE equipment_place_id IN (SELECT id FROM temp_equipment_place_ids);

DELETE FROM equipment_place_key_values
WHERE equipment_place_id IN (SELECT id FROM temp_equipment_place_ids);

DELETE FROM equipment_place_equipment_positions
WHERE equipment_place_id IN (SELECT id FROM temp_equipment_place_ids);

DELETE FROM equipment_position_key_values
WHERE equipment_position_id IN (SELECT id FROM temp_equipment_position_ids);

DELETE FROM equipment_position
WHERE id IN (SELECT id FROM temp_equipment_position_ids);

DELETE FROM equipment_place
WHERE id IN (SELECT id FROM temp_equipment_place_ids);

-- ============================================================
-- accessibility_assessment, accessibility_limitation
-- ============================================================
DROP TABLE IF EXISTS temp_assessment_ids;
CREATE TEMP TABLE temp_assessment_ids AS
SELECT id FROM accessibility_assessment AS t
WHERE
    NOT EXISTS (
        SELECT 1 FROM access_space
        WHERE accessibility_assessment_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM boarding_position
        WHERE accessibility_assessment_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_area
        WHERE accessibility_assessment_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking
        WHERE accessibility_assessment_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM quay
        WHERE accessibility_assessment_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM stop_place
        WHERE accessibility_assessment_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM point_of_interest
        WHERE accessibility_assessment_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_bay
        WHERE accessibility_assessment_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_entrance
        WHERE accessibility_assessment_id = t.id
    );

DROP TABLE IF EXISTS temp_limitation_ids;
CREATE TEMP TABLE temp_limitation_ids AS
SELECT limitations_id FROM accessibility_assessment_limitations
WHERE accessibility_assessment_id IN (SELECT id FROM temp_assessment_ids);

DELETE FROM accessibility_assessment_limitations
WHERE accessibility_assessment_id IN (SELECT id FROM temp_assessment_ids);

-- on ne supprime que les limitations qui ne sont plus liées à aucun assessment
DELETE FROM accessibility_limitation al
WHERE al.id IN (SELECT limitations_id FROM temp_limitation_ids)
  AND NOT EXISTS (
    SELECT 1 FROM accessibility_assessment_limitations aal
    WHERE aal.limitations_id = al.id
);

DELETE FROM accessibility_assessment
WHERE id IN (SELECT id FROM temp_assessment_ids);

-- ============================================================
-- alternative_name
-- ============================================================
DELETE FROM alternative_name t
WHERE
    NOT EXISTS (
        SELECT 1 FROM boarding_position_alternative_names
        WHERE alternative_names_id=t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM stop_place_alternative_names
        WHERE alternative_names_id=t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM quay_alternative_names
        WHERE alternative_names_id=t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_area_alternative_names
        WHERE alternative_names_id=t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM access_space_alternative_names
        WHERE alternative_names_id=t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_alternative_names
        WHERE alternative_names_id=t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM group_of_stop_places_alternative_names
        WHERE alternative_names_id=t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM point_of_interest_alternative_names
        WHERE alternative_names_id=t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_bay_alternative_names
        WHERE alternative_names_id=t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_entrance_alternative_names
        WHERE alternative_names_id=t.id
    );

-- ============================================================
-- check_constraint
-- ============================================================
DROP TABLE IF EXISTS temp_constraint_ids;
CREATE TEMP TABLE temp_constraint_ids AS
SELECT id FROM check_constraint t
WHERE
    NOT EXISTS (
        SELECT 1 FROM quay_check_constraints
        WHERE check_constraints_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_area_check_constraints
        WHERE check_constraints_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM access_space_check_constraints
        WHERE check_constraints_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM boarding_position_check_constraints
        WHERE check_constraints_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_bay_check_constraints
        WHERE check_constraints_id = t.id
    )
  AND
    NOT EXISTS (
        SELECT 1 FROM parking_entrance_check_constraints
        WHERE check_constraints_id = t.id
    );

DELETE FROM check_constraint_key_values
WHERE check_constraint_id IN (SELECT id FROM temp_constraint_ids);

DELETE FROM check_constraint
WHERE id IN (SELECT id FROM temp_constraint_ids);

-- ============================================================
-- persistable_polygon
-- ============================================================
-- Après equipment_place, qui a aussi un polygon_id.
-- L'ancien deleteAllParkings ne supprimait jamais les polygones des parkings, zones, places et entrées.
DELETE FROM persistable_polygon p
WHERE NOT EXISTS (SELECT 1 FROM access_space      WHERE polygon_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM boarding_position WHERE polygon_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM equipment_place   WHERE polygon_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM parking           WHERE polygon_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM parking_area      WHERE polygon_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM parking_bay       WHERE polygon_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM parking_entrance  WHERE polygon_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM point_of_interest WHERE polygon_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM quay              WHERE polygon_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM stop_place        WHERE polygon_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM tariff_zone       WHERE polygon_id = p.id)
  AND NOT EXISTS (SELECT 1 FROM topographic_place WHERE polygon_id = p.id);

-- ============================================================
-- value, value_items
-- ============================================================
-- En dernier : les sections précédentes ont vidé des tables *_key_values.
-- L'ancien deleteAllParkings supprimait value_items et les tables parking*_key_values, mais jamais value.
DROP TABLE IF EXISTS temp_orphan_value_ids;
CREATE TEMP TABLE temp_orphan_value_ids AS
SELECT id FROM value v
WHERE NOT EXISTS (SELECT 1 FROM access_space_key_values                     WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM boarding_position_key_values                WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM check_constraint_key_values                 WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM equipment_place_key_values                  WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM equipment_position_key_values               WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM group_of_stop_places_key_values             WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM level_key_values                            WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM organisation_key_values                     WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM parking_key_values                          WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM parking_area_key_values                     WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM parking_bay_key_values                      WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM parking_entrance_key_values                 WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM passenger_capacity_key_values               WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM path_junction_key_values                    WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM path_link_key_values                        WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM point_of_interest_key_values                WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM point_of_interest_classification_key_values WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM quay_key_values                             WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM stop_place_key_values                       WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM tariff_zone_key_values                      WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM topographic_place_key_values                WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM transport_type_key_values                   WHERE key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM type_of_payment_method_key_values           WHERE key_values_id = v.id);

DELETE FROM value_items
WHERE value_id IN (SELECT id FROM temp_orphan_value_ids);

DELETE FROM value
WHERE id IN (SELECT id FROM temp_orphan_value_ids);

-- ============================================================
-- tables et index temporaires
-- ============================================================
DROP TABLE IF EXISTS temp_availability_condition_ids;
DROP TABLE IF EXISTS temp_unused_day_type_ids;
DROP TABLE IF EXISTS temp_equipment_place_ids;
DROP TABLE IF EXISTS temp_equipment_position_ids;
DROP TABLE IF EXISTS temp_assessment_ids;
DROP TABLE IF EXISTS temp_limitation_ids;
DROP TABLE IF EXISTS temp_constraint_ids;
DROP TABLE IF EXISTS temp_orphan_value_ids;

DROP INDEX IF EXISTS tmp_cleanup_quay_aa_idx;
DROP INDEX IF EXISTS tmp_cleanup_stop_place_aa_idx;
DROP INDEX IF EXISTS tmp_cleanup_access_space_aa_idx;
DROP INDEX IF EXISTS tmp_cleanup_boarding_position_aa_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_aa_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_area_aa_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_bay_aa_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_entrance_aa_idx;
DROP INDEX IF EXISTS tmp_cleanup_poi_aa_idx;
DROP INDEX IF EXISTS tmp_cleanup_quay_polygon_idx;
DROP INDEX IF EXISTS tmp_cleanup_stop_place_polygon_idx;
DROP INDEX IF EXISTS tmp_cleanup_access_space_polygon_idx;
DROP INDEX IF EXISTS tmp_cleanup_boarding_position_polygon_idx;
DROP INDEX IF EXISTS tmp_cleanup_equipment_place_polygon_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_polygon_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_area_polygon_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_bay_polygon_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_entrance_polygon_idx;
DROP INDEX IF EXISTS tmp_cleanup_poi_polygon_idx;
DROP INDEX IF EXISTS tmp_cleanup_tariff_zone_polygon_idx;
DROP INDEX IF EXISTS tmp_cleanup_topographic_place_polygon_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_bay_kv_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_entrance_kv_idx;
DROP INDEX IF EXISTS tmp_cleanup_poi_kv_idx;
DROP INDEX IF EXISTS tmp_cleanup_poi_classification_kv_idx;
DROP INDEX IF EXISTS tmp_cleanup_organisation_kv_idx;
DROP INDEX IF EXISTS tmp_cleanup_ep_positions_ep_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_bay_ep_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_entrance_ep_idx;
DROP INDEX IF EXISTS tmp_cleanup_poi_ep_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_bay_an_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_entrance_an_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_bay_cc_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_entrance_cc_idx;
DROP INDEX IF EXISTS tmp_cleanup_parking_ac_idx;
DROP INDEX IF EXISTS tmp_cleanup_ac_day_types_dt_idx;
DROP INDEX IF EXISTS tmp_cleanup_poi_opening_hours_dt_idx;
DROP INDEX IF EXISTS tmp_cleanup_day_type_time_band_tb_idx;
DROP INDEX IF EXISTS tmp_cleanup_day_type_days_of_week_idx;
DROP INDEX IF EXISTS tmp_cleanup_day_type_holiday_types_idx;

COMMIT;
