-- Parking areas imported from a Tiamat export were stored with the ":LOC" suffix added by the export.
-- Their number was not reserved and could be given to another area: both had the same id once exported.
-- The suffix is removed. When several parkings use the same id, one keeps it and the areas of the others get a new number.
CREATE TEMP TABLE parking_area_new_id ON COMMIT DROP AS
WITH area AS (
    SELECT pa.id AS area_id, ppa.parking_id, p.netex_id AS parking_netex_id,
           pa.netex_id AS old_id, regexp_replace(pa.netex_id, ':LOC$', '') AS short_id
    FROM parking_area pa
    LEFT JOIN parking_parking_areas ppa ON ppa.parking_areas_id = pa.id
    LEFT JOIN parking p ON p.id = ppa.parking_id
    WHERE pa.netex_id ~ '^[^:]+:ParkingArea:[0-9]+(:LOC)?$'
),
-- One row for all the versions of an area
holder AS (
    SELECT short_id, old_id, parking_netex_id,
           row_number() OVER (PARTITION BY short_id
                              ORDER BY (parking_netex_id IS NULL), (old_id <> short_id), parking_netex_id) AS holder_rank
    FROM area
    GROUP BY short_id, old_id, parking_netex_id
),
last_number AS (
    SELECT greatest(
        (SELECT coalesce(max(id_value), 0) FROM id_generator WHERE table_name = 'ParkingArea'),
        (SELECT coalesce(max(split_part(short_id, ':', 3)::bigint), 0) FROM area)
    ) AS value
),
renumbered AS (
    SELECT holder.old_id, holder.parking_netex_id,
           split_part(holder.short_id, ':', 1) || ':ParkingArea:'
               || (last_number.value + row_number() OVER (ORDER BY holder.short_id, holder.holder_rank)) AS new_id
    FROM holder
    CROSS JOIN last_number
    WHERE holder.holder_rank > 1
)
SELECT area.*, coalesce(renumbered.new_id, area.short_id) AS new_id
FROM area
LEFT JOIN renumbered ON renumbered.old_id = area.old_id
                    AND renumbered.parking_netex_id IS NOT DISTINCT FROM area.parking_netex_id;

-- Entrances refer to the areas of their own parking
UPDATE parking_entrance pe
SET area_ref = ids.new_id
FROM parking_area_new_id ids
WHERE pe.area_ref = ids.old_id
  AND ids.new_id <> ids.old_id
  AND ids.parking_id IN (pe.parking_id, pe.passenger_parking_id);

-- The ids given up are released before the suffix is removed: (netex_id, version) is unique
UPDATE parking_area pa
SET netex_id = ids.new_id
FROM parking_area_new_id ids
WHERE pa.id = ids.area_id
  AND ids.new_id <> ids.short_id;

UPDATE parking_area pa
SET netex_id = ids.new_id
FROM parking_area_new_id ids
WHERE pa.id = ids.area_id
  AND ids.new_id = ids.short_id
  AND ids.new_id <> ids.old_id;

-- Renumbered areas keep the previous id as original id: files exported before the migration still contain it.
-- Not when the parking also has the area keeping this id: the id refers to that one.
CREATE TEMP TABLE parking_area_original_id ON COMMIT DROP AS
SELECT ids.area_id, ids.short_id, kv.key_values_id AS value_id, kv.key_values_id IS NULL AS is_new
FROM parking_area_new_id ids
LEFT JOIN parking_area_key_values kv ON kv.parking_area_id = ids.area_id AND kv.key_values_key = 'imported-id'
WHERE ids.new_id <> ids.short_id
  AND NOT EXISTS (SELECT 1 FROM parking_area_new_id keeper
                  WHERE keeper.new_id = ids.short_id AND keeper.parking_netex_id = ids.parking_netex_id);

UPDATE parking_area_original_id SET value_id = nextval('value_seq') WHERE is_new;

INSERT INTO value (id)
SELECT value_id FROM parking_area_original_id WHERE is_new;

INSERT INTO parking_area_key_values (parking_area_id, key_values_id, key_values_key)
SELECT area_id, value_id, 'imported-id' FROM parking_area_original_id WHERE is_new;

INSERT INTO value_items (value_id, items)
SELECT value_id, short_id FROM parking_area_original_id original
WHERE NOT EXISTS (SELECT 1 FROM value_items vi WHERE vi.value_id = original.value_id AND vi.items = original.short_id);

INSERT INTO id_generator (table_name, id_value)
SELECT DISTINCT 'ParkingArea', split_part(new_id, ':', 3)::bigint
FROM parking_area_new_id
ON CONFLICT DO NOTHING;
