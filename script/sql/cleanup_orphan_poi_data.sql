DELETE FROM point_of_interest_facility_set
WHERE id NOT IN (SELECT point_of_interest_facility_set_id FROM point_of_interest WHERE point_of_interest_facility_set_id IS NOT NULL );

DELETE FROM point_of_interest_key_values
WHERE point_of_interest_id NOT IN (SELECT id FROM point_of_interest );

DELETE FROM point_of_interest_equipment_places
WHERE point_of_interest_id NOT IN (SELECT id FROM point_of_interest );

DELETE FROM point_of_interest_adjacent_sites
WHERE point_of_interest_id NOT IN (SELECT id FROM point_of_interest );

DROP TABLE IF EXISTS temp_day_type_ids;
CREATE TEMP TABLE IF NOT EXISTS temp_day_type_ids AS
SELECT day_type_id FROM point_of_interest_opening_hours_day_type
WHERE point_of_interest_opening_hours_id IN (
    SELECT poioh.id FROM point_of_interest_opening_hours poioh
    WHERE NOT EXISTS (
        SELECT point_of_interest_opening_hours_id FROM point_of_interest
        WHERE point_of_interest_opening_hours_id = poioh.id
    ))
AND NOT EXISTS (SELECT day_types_id FROM availability_condition_day_types
        WHERE day_types_id = day_type_id);

DROP TABLE IF EXISTS temp_time_band_ids;
CREATE TEMP TABLE IF NOT EXISTS temp_time_band_ids AS
SELECT id FROM time_band
WHERE id IN (
    SELECT time_band_id FROM day_type_time_band
    WHERE day_type_id IN (SELECT day_type_id FROM temp_day_type_ids)
);

DELETE FROM day_type_time_band
WHERE day_type_id IN (SELECT day_type_id FROM temp_day_type_ids);

DELETE FROM time_band
WHERE id in (SELECT id FROM temp_time_band_ids);

DELETE FROM point_of_interest_opening_hours_day_type
WHERE point_of_interest_opening_hours_id NOT IN (SELECT point_of_interest_opening_hours_id FROM point_of_interest WHERE point_of_interest_opening_hours_id IS NOT NULL);

DELETE FROM day_type_holiday_types
WHERE day_type_id IN (SELECT day_type_id FROM temp_day_type_ids);

DELETE FROM day_type_days_of_week
WHERE day_type_id IN (SELECT day_type_id FROM temp_day_type_ids);

DELETE FROM day_type_additional_properties
WHERE day_type_id IN (SELECT day_type_id FROM temp_day_type_ids);

DELETE FROM day_type
WHERE id IN (SELECT day_type_id FROM temp_day_type_ids);

DELETE FROM point_of_interest_opening_hours poioh
WHERE NOT EXISTS (SELECT point_of_interest_opening_hours_id FROM point_of_interest WHERE point_of_interest_opening_hours_id = poioh.id);

DROP TABLE IF EXISTS temp_equipment_place_ids;
CREATE TEMP TABLE IF NOT EXISTS temp_equipment_place_ids AS
SELECT ep.id FROM equipment_place ep
WHERE
    NOT EXISTS(
        SELECT equipment_places_id FROM access_space_equipment_places
        WHERE equipment_places_id = ep.id
    )
  AND
    NOT EXISTS (
        SELECT equipment_places_id FROM quay_equipment_places
        WHERE equipment_places_id = ep.id
    )
  AND
    NOT EXISTS (
        SELECT equipment_places_id FROM parking_equipment_places
        WHERE equipment_places_id = ep.id
    )
  AND
    NOT EXISTS (
        SELECT equipment_places_id FROM boarding_position_equipment_places
        WHERE equipment_places_id = ep.id
    )
  AND
    NOT EXISTS (
        SELECT equipment_places_id FROM parking_area_equipment_places
        WHERE equipment_places_id = ep.id
    )
  AND
    NOT EXISTS (
        SELECT equipment_places_id FROM stop_place_equipment_places
        WHERE equipment_places_id = ep.id
    )
  AND
    NOT EXISTS (
        SELECT equipment_places_id FROM parking_bay_equipment_places
        WHERE equipment_places_id = ep.id
    )
  AND
    NOT EXISTS (
        SELECT equipment_places_id FROM parking_entrance_equipment_places
        WHERE equipment_places_id = ep.id
    )
  AND
    NOT EXISTS (
        SELECT equipment_places_id FROM point_of_interest_equipment_places
        WHERE equipment_places_id = ep.id
    );

DROP TABLE IF EXISTS temp_equipment_position_ids;
CREATE TEMP TABLE IF NOT EXISTS temp_equipment_position_ids AS
SELECT equipment_positions_id FROM equipment_place_equipment_positions
WHERE equipment_place_id IN (SELECT id FROM temp_equipment_place_ids);

DELETE FROM equipment_place_equipment_positions
WHERE equipment_place_id IN (SELECT id FROM temp_equipment_place_ids);

DELETE FROM equipment_position_key_values
WHERE equipment_position_id IN (SELECT equipment_positions_id FROM temp_equipment_position_ids);

DELETE FROM equipment_position
WHERE id IN (SELECT equipment_positions_id FROM temp_equipment_position_ids);

DELETE FROM equipment_place_key_values
WHERE equipment_place_id IN (SELECT id FROM temp_equipment_place_ids);

DELETE FROM equipment_place
WHERE id IN (SELECT id FROM temp_equipment_place_ids);

DROP TABLE IF EXISTS temp_assessment_ids;
CREATE TEMP TABLE IF NOT EXISTS temp_assessment_ids AS
SELECT aa.id FROM accessibility_assessment aa
WHERE
    NOT EXISTS (
        SELECT accessibility_assessment_id FROM access_space
        WHERE accessibility_assessment_id = aa.id
    )
  AND
    NOT EXISTS (
        SELECT accessibility_assessment_id FROM boarding_position
        WHERE accessibility_assessment_id = aa.id
    )
  AND
    NOT EXISTS (
        SELECT accessibility_assessment_id FROM parking_area
        WHERE accessibility_assessment_id = aa.id
    )
  AND
    NOT EXISTS (
        SELECT accessibility_assessment_id FROM parking
        WHERE accessibility_assessment_id = aa.id
    )
  AND
    NOT EXISTS (
        SELECT accessibility_assessment_id FROM quay
        WHERE accessibility_assessment_id = aa.id
    )
  AND
    NOT EXISTS (
        SELECT accessibility_assessment_id FROM stop_place
        WHERE accessibility_assessment_id = aa.id
    )
  AND
    NOT EXISTS (
        SELECT accessibility_assessment_id FROM point_of_interest
        WHERE accessibility_assessment_id = aa.id
    )
  AND
    NOT EXISTS (
        SELECT accessibility_assessment_id FROM parking_bay
        WHERE accessibility_assessment_id = aa.id
    )
  AND
    NOT EXISTS (
        SELECT accessibility_assessment_id FROM parking_entrance
        WHERE accessibility_assessment_id = aa.id
    );

DROP TABLE IF EXISTS temp_limitation_ids;
CREATE TEMP TABLE IF NOT EXISTS temp_limitation_ids AS
SELECT limitations_id FROM accessibility_assessment_limitations
WHERE accessibility_assessment_id IN (SELECT id FROM temp_assessment_ids);

DELETE FROM accessibility_assessment_limitations
WHERE accessibility_assessment_id IN (SELECT id FROM temp_assessment_ids);

DELETE FROM accessibility_limitation
WHERE id IN (SELECT limitations_id FROM temp_limitation_ids)
  AND NOT EXISTS (SELECT 1 FROM accessibility_assessment_limitations
                  WHERE limitations_id = accessibility_limitation.id);

DELETE FROM accessibility_assessment
WHERE id IN (SELECT id FROM temp_assessment_ids);

DELETE FROM alternative_name
WHERE
    id NOT IN (
        SELECT alternative_names_id FROM boarding_position_alternative_names
    )
  AND
    id NOT IN (
        SELECT alternative_names_id FROM stop_place_alternative_names
    )
  AND
    id NOT IN (
        SELECT alternative_names_id FROM quay_alternative_names
    )
  AND
    id NOT IN (
        SELECT alternative_names_id FROM parking_area_alternative_names
    )
  AND
    id NOT IN (
        SELECT alternative_names_id FROM access_space_alternative_names
    )
  AND
    id NOT IN (
        SELECT alternative_names_id FROM parking_alternative_names
    )
  AND
    id NOT IN (
        SELECT alternative_names_id FROM group_of_stop_places_alternative_names
    )
  AND
    id NOT IN (
        SELECT alternative_names_id FROM point_of_interest_alternative_names
    )
  AND
    id NOT IN (
        SELECT alternative_names_id FROM parking_bay_alternative_names
    )
  AND
    id NOT IN (
        SELECT alternative_names_id FROM parking_entrance_alternative_names
    );

-- Installed equipment: a place equipment (owned by a stop_place, quay, poi...) has children linked by
-- installed_equipment_version_structure_installed_equipment. Children are never owned directly, so the
-- orphan test must be made on the PARENT (place_equipment_id), never on the child itself.
-- 1. links whose parent place equipment is not owned by anything
DELETE FROM installed_equipment_version_structure_installed_equipment l
WHERE NOT EXISTS (SELECT 1 FROM parking p WHERE p.place_equipments_id = l.place_equipment_id)
  AND NOT EXISTS (SELECT 1 FROM access_space a WHERE a.place_equipments_id = l.place_equipment_id)
  AND NOT EXISTS (SELECT 1 FROM boarding_position b WHERE b.place_equipments_id = l.place_equipment_id)
  AND NOT EXISTS (SELECT 1 FROM parking_area pa WHERE pa.place_equipments_id = l.place_equipment_id)
  AND NOT EXISTS (SELECT 1 FROM quay q WHERE q.place_equipments_id = l.place_equipment_id)
  AND NOT EXISTS (SELECT 1 FROM stop_place sp WHERE sp.place_equipments_id = l.place_equipment_id)
  AND NOT EXISTS (SELECT 1 FROM point_of_interest poi WHERE poi.place_equipments_id = l.place_equipment_id)
  AND NOT EXISTS (SELECT 1 FROM parking_bay pb WHERE pb.place_equipments_id = l.place_equipment_id)
  AND NOT EXISTS (SELECT 1 FROM parking_entrance pe WHERE pe.place_equipments_id = l.place_equipment_id);

-- 2. equipment that is not owned and is not the child of a remaining link (= orphan parents and orphan children)
DELETE FROM installed_equipment_version_structure ievs
WHERE NOT EXISTS (SELECT 1 FROM installed_equipment_version_structure_installed_equipment ie
                  WHERE ie.installed_equipment_id = ievs.id)
  AND NOT EXISTS (SELECT 1 FROM parking p WHERE p.place_equipments_id = ievs.id)
  AND NOT EXISTS (SELECT 1 FROM access_space a WHERE a.place_equipments_id = ievs.id)
  AND NOT EXISTS (SELECT 1 FROM boarding_position b WHERE b.place_equipments_id = ievs.id)
  AND NOT EXISTS (SELECT 1 FROM parking_area pa WHERE pa.place_equipments_id = ievs.id)
  AND NOT EXISTS (SELECT 1 FROM quay q WHERE q.place_equipments_id = ievs.id)
  AND NOT EXISTS (SELECT 1 FROM stop_place sp WHERE sp.place_equipments_id = ievs.id)
  AND NOT EXISTS (SELECT 1 FROM point_of_interest poi WHERE poi.place_equipments_id = ievs.id)
  AND NOT EXISTS (SELECT 1 FROM parking_bay pb WHERE pb.place_equipments_id = ievs.id)
  AND NOT EXISTS (SELECT 1 FROM parking_entrance pe WHERE pe.place_equipments_id = ievs.id);

DELETE FROM persistable_polygon pp
WHERE NOT EXISTS (SELECT 1 FROM access_space        t WHERE t.polygon_id = pp.id)
  AND NOT EXISTS (SELECT 1 FROM boarding_position   t WHERE t.polygon_id = pp.id)
  AND NOT EXISTS (SELECT 1 FROM equipment_place     t WHERE t.polygon_id = pp.id)
  AND NOT EXISTS (SELECT 1 FROM parking             t WHERE t.polygon_id = pp.id)
  AND NOT EXISTS (SELECT 1 FROM parking_area        t WHERE t.polygon_id = pp.id)
  AND NOT EXISTS (SELECT 1 FROM parking_bay         t WHERE t.polygon_id = pp.id)
  AND NOT EXISTS (SELECT 1 FROM parking_entrance    t WHERE t.polygon_id = pp.id)
  AND NOT EXISTS (SELECT 1 FROM point_of_interest   t WHERE t.polygon_id = pp.id)
  AND NOT EXISTS (SELECT 1 FROM quay                t WHERE t.polygon_id = pp.id)
  AND NOT EXISTS (SELECT 1 FROM stop_place          t WHERE t.polygon_id = pp.id)
  AND NOT EXISTS (SELECT 1 FROM tariff_zone         t WHERE t.polygon_id = pp.id)
  AND NOT EXISTS (SELECT 1 FROM topographic_place   t WHERE t.polygon_id = pp.id);

DROP TABLE IF EXISTS temp_orphan_value_ids;
CREATE TEMP TABLE IF NOT EXISTS temp_orphan_value_ids AS
SELECT v.id FROM value v
WHERE NOT EXISTS (SELECT 1 FROM access_space_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM boarding_position_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM check_constraint_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM equipment_place_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM equipment_position_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM group_of_stop_places_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM level_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM organisation_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM parking_area_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM parking_bay_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM parking_entrance_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM parking_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM passenger_capacity_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM path_junction_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM path_link_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM point_of_interest_classification_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM point_of_interest_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM quay_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM stop_place_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM tariff_zone_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM topographic_place_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM transport_type_key_values t WHERE t.key_values_id = v.id)
  AND NOT EXISTS (SELECT 1 FROM type_of_payment_method_key_values t WHERE t.key_values_id = v.id);

DELETE FROM value_items
WHERE value_id IN (SELECT id FROM temp_orphan_value_ids);

DELETE FROM value
WHERE id IN (SELECT id FROM temp_orphan_value_ids);

DROP TABLE IF EXISTS temp_day_type_ids;
DROP TABLE IF EXISTS temp_time_band_ids;
DROP TABLE IF EXISTS temp_assessment_ids;
DROP TABLE IF EXISTS temp_limitation_ids;
DROP TABLE IF EXISTS temp_equipment_place_ids;
DROP TABLE IF EXISTS temp_equipment_position_ids;
DROP TABLE IF EXISTS temp_orphan_value_ids;