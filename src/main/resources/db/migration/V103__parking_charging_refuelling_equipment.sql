ALTER TABLE installed_equipment_version_structure ADD COLUMN fuel_type varchar(255);
ALTER TABLE installed_equipment_version_structure ADD COLUMN free_recharging boolean;
ALTER TABLE installed_equipment_version_structure ADD COLUMN reservation_required boolean;
ALTER TABLE installed_equipment_version_structure ADD COLUMN reservation_url varchar(1000);
ALTER TABLE installed_equipment_version_structure ADD COLUMN maximum_power numeric(19,2);
ALTER TABLE installed_equipment_version_structure ADD COLUMN grid_voltage numeric(19,2);
