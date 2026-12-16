ALTER TABLE parking
    ADD COLUMN IF NOT EXISTS short_name_value                     character varying(255),
    ADD COLUMN IF NOT EXISTS short_name_lang                      character varying(5),
    ADD COLUMN IF NOT EXISTS public_code                          character varying(255),
    ADD COLUMN IF NOT EXISTS topographic_place_ref                character varying(255),
    ADD COLUMN IF NOT EXISTS parent_zone_ref                      character varying(255),
    ADD COLUMN IF NOT EXISTS type_of_parking_name                 character varying(255),
    ADD COLUMN IF NOT EXISTS owner_name                           character varying(255),
    ADD COLUMN IF NOT EXISTS owner_organisation_type              character varying(50),
    ADD COLUMN IF NOT EXISTS operator_siret                       character varying(255),
    ADD COLUMN IF NOT EXISTS operator_organisation_type           character varying(50),
    ADD COLUMN IF NOT EXISTS default_currency                     character varying(3),
    ADD COLUMN IF NOT EXISTS payment_by_mobile_phone_number_to_pay character varying(255),
    ADD COLUMN IF NOT EXISTS payment_by_mobile_support_phone_number character varying(255),
    ADD COLUMN IF NOT EXISTS payment_by_mobile_payment_url        character varying(1000),
    ADD COLUMN IF NOT EXISTS payment_by_mobile_app_download_url   character varying(1000);

CREATE TABLE IF NOT EXISTS parking_currencies_accepted
(
    parking_id          bigint NOT NULL,
    currencies_accepted character varying(3)
);

ALTER TABLE ONLY parking_currencies_accepted
    ADD CONSTRAINT parking_currencies_accepted_fk FOREIGN KEY (parking_id) REFERENCES parking (id);

CREATE INDEX IF NOT EXISTS idx_parking_currencies_accepted_parking_id ON parking_currencies_accepted (parking_id);

ALTER TABLE postal_address
    ADD COLUMN IF NOT EXISTS address_line2       character varying(255),
    ADD COLUMN IF NOT EXISTS house_number        character varying(255),
    ADD COLUMN IF NOT EXISTS building_name       character varying(255),
    ADD COLUMN IF NOT EXISTS suburb              character varying(255),
    ADD COLUMN IF NOT EXISTS post_code_extension character varying(255),
    ADD COLUMN IF NOT EXISTS country_ref         character varying(255),
    ADD COLUMN IF NOT EXISTS country_name        character varying(255);

ALTER TABLE parking_entrance
    ADD COLUMN IF NOT EXISTS public_code          character varying(255),
    ADD COLUMN IF NOT EXISTS entrance_type        character varying(50),
    ADD COLUMN IF NOT EXISTS is_external          boolean,
    ADD COLUMN IF NOT EXISTS is_entry             boolean,
    ADD COLUMN IF NOT EXISTS is_exit              boolean,
    ADD COLUMN IF NOT EXISTS width                numeric,
    ADD COLUMN IF NOT EXISTS height               numeric,
    ADD COLUMN IF NOT EXISTS area_ref             character varying(255),
    ADD COLUMN IF NOT EXISTS passenger_parking_id bigint;

ALTER TABLE ONLY parking_entrance
    ADD CONSTRAINT fk_parking_entrance_passenger_parking FOREIGN KEY (passenger_parking_id) REFERENCES parking (id) ON DELETE CASCADE;

CREATE INDEX IF NOT EXISTS idx_parking_entrance_passenger_parking_id ON parking_entrance (passenger_parking_id);

ALTER TABLE parking_area
    ADD COLUMN IF NOT EXISTS parking_payment_code character varying(255),
    ADD COLUMN IF NOT EXISTS maximum_length       numeric,
    ADD COLUMN IF NOT EXISTS maximum_width        numeric,
    ADD COLUMN IF NOT EXISTS maximum_weight       numeric;

ALTER TABLE parking_bay
    ADD COLUMN IF NOT EXISTS parking_payment_code character varying(255);

ALTER TABLE parking_properties
    ADD COLUMN IF NOT EXISTS maximum_stay       character varying(255),
    ADD COLUMN IF NOT EXISTS secure_parking     boolean,
    ADD COLUMN IF NOT EXISTS bay_geometry       character varying(50),
    ADD COLUMN IF NOT EXISTS parking_visibility character varying(50);

CREATE TABLE IF NOT EXISTS parking_properties_parking_stay_list
(
    parking_properties_id bigint NOT NULL,
    parking_stay_list     character varying(255)
);

ALTER TABLE ONLY parking_properties_parking_stay_list
    ADD CONSTRAINT fk_ppsl_pp_id FOREIGN KEY (parking_properties_id) REFERENCES parking_properties (id);

CREATE TABLE IF NOT EXISTS parking_properties_transport_type_refs
(
    parking_properties_id bigint NOT NULL,
    transport_type_refs   character varying(255)
);

ALTER TABLE ONLY parking_properties_transport_type_refs
    ADD CONSTRAINT fk_pttr_pp_id FOREIGN KEY (parking_properties_id) REFERENCES parking_properties (id);

ALTER TABLE day_type
    ADD COLUMN IF NOT EXISTS earliest_time time without time zone,
    ADD COLUMN IF NOT EXISTS day_length    character varying(255);

CREATE TABLE IF NOT EXISTS availability_condition_time_bands
(
    availability_condition_id bigint NOT NULL,
    time_bands_id             bigint NOT NULL
);

ALTER TABLE ONLY availability_condition_time_bands
    ADD CONSTRAINT fk_actb_ac_id FOREIGN KEY (availability_condition_id) REFERENCES availability_condition (id);

ALTER TABLE ONLY availability_condition_time_bands
    ADD CONSTRAINT fk_actb_tb_id FOREIGN KEY (time_bands_id) REFERENCES time_band (id);

ALTER TABLE day_type
    ADD COLUMN IF NOT EXISTS name_value        character varying(255),
    ADD COLUMN IF NOT EXISTS name_lang         character varying(5),
    ADD COLUMN IF NOT EXISTS description_value character varying(4000),
    ADD COLUMN IF NOT EXISTS description_lang  character varying(5);

CREATE TABLE IF NOT EXISTS day_type_additional_properties
(
    day_type_id    bigint  NOT NULL,
    property_order integer NOT NULL,
    days_of_week   character varying(255),
    holiday_types  character varying(255),
    PRIMARY KEY (day_type_id, property_order)
);

ALTER TABLE ONLY day_type_additional_properties
    ADD CONSTRAINT fk_dtap_dt_id FOREIGN KEY (day_type_id) REFERENCES day_type (id);

ALTER TABLE day_type
    ADD COLUMN IF NOT EXISTS property_name        character varying(255),
    ADD COLUMN IF NOT EXISTS property_description character varying(4000),
    ADD COLUMN IF NOT EXISTS weeks_of_month       character varying(255),
    ADD COLUMN IF NOT EXISTS month_of_year        character varying(255),
    ADD COLUMN IF NOT EXISTS day_of_month         character varying(255),
    ADD COLUMN IF NOT EXISTS day_of_year          character varying(255),
    ADD COLUMN IF NOT EXISTS country_ref          character varying(255),
    ADD COLUMN IF NOT EXISTS seasons              character varying(255),
    ADD COLUMN IF NOT EXISTS tides                character varying(255),
    ADD COLUMN IF NOT EXISTS day_event            character varying(255),
    ADD COLUMN IF NOT EXISTS crowding             character varying(255);

ALTER TABLE day_type_additional_properties
    ADD COLUMN IF NOT EXISTS property_name        character varying(255),
    ADD COLUMN IF NOT EXISTS property_description character varying(4000),
    ADD COLUMN IF NOT EXISTS weeks_of_month       character varying(255),
    ADD COLUMN IF NOT EXISTS month_of_year        character varying(255),
    ADD COLUMN IF NOT EXISTS day_of_month         character varying(255),
    ADD COLUMN IF NOT EXISTS day_of_year          character varying(255),
    ADD COLUMN IF NOT EXISTS country_ref          character varying(255),
    ADD COLUMN IF NOT EXISTS seasons              character varying(255),
    ADD COLUMN IF NOT EXISTS tides                character varying(255),
    ADD COLUMN IF NOT EXISTS day_event            character varying(255),
    ADD COLUMN IF NOT EXISTS crowding             character varying(255);

CREATE TABLE IF NOT EXISTS availability_condition_operating_days
(
    availability_condition_id bigint  NOT NULL,
    day_order                 integer NOT NULL,
    calendar_date             timestamp without time zone,
    earliest_time             time without time zone,
    day_length                character varying(255),
    name                      character varying(255),
    PRIMARY KEY (availability_condition_id, day_order)
);

ALTER TABLE ONLY availability_condition_operating_days
    ADD CONSTRAINT fk_acod_ac_id FOREIGN KEY (availability_condition_id) REFERENCES availability_condition (id);
