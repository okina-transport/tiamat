ALTER TABLE parking
    ADD COLUMN IF NOT EXISTS gated    character varying(50),
    ADD COLUMN IF NOT EXISTS lighting character varying(50),
    ADD COLUMN IF NOT EXISTS image    character varying(1000);

ALTER TABLE parking_area
    ADD COLUMN IF NOT EXISTS gated    character varying(50),
    ADD COLUMN IF NOT EXISTS lighting character varying(50),
    ADD COLUMN IF NOT EXISTS image    character varying(1000);

ALTER TABLE parking_bay
    ADD COLUMN IF NOT EXISTS gated    character varying(50),
    ADD COLUMN IF NOT EXISTS lighting character varying(50),
    ADD COLUMN IF NOT EXISTS image    character varying(1000);

ALTER TABLE parking_entrance
    ADD COLUMN IF NOT EXISTS gated    character varying(50),
    ADD COLUMN IF NOT EXISTS lighting character varying(50);

ALTER TABLE availability_condition
    ADD COLUMN IF NOT EXISTS imported_id                 character varying(255),
    ADD COLUMN IF NOT EXISTS with_condition_ref          character varying(255),
    ADD COLUMN IF NOT EXISTS with_condition_ref_external boolean;

CREATE TABLE IF NOT EXISTS parking_validity_triggers
(
    parking_id                  bigint  NOT NULL,
    trigger_order               integer NOT NULL,
    imported_id                 character varying(255),
    name                        character varying(255),
    description                 character varying(4000),
    private_code                character varying(255),
    trigger_object_ref          character varying(255),
    trigger_object_ref_class    character varying(255),
    with_condition_ref          character varying(255),
    with_condition_ref_external boolean,
    PRIMARY KEY (parking_id, trigger_order)
);

ALTER TABLE ONLY parking_validity_triggers
    ADD CONSTRAINT fk_parking_validity_triggers_parking_id FOREIGN KEY (parking_id) REFERENCES parking (id);

CREATE TABLE IF NOT EXISTS parking_responsibility_roles
(
    parking_id                      bigint  NOT NULL,
    role_order                      integer NOT NULL,
    responsibility_set_role         boolean,
    stakeholder_role_types          character varying(255),
    data_role_types                 character varying(255),
    type_of_responsibility_role_ref character varying(255),
    type_of_responsibility_role_external boolean,
    type_of_responsibility_role_name character varying(255),
    type_of_responsibility_role_short_name character varying(255),
    type_of_responsibility_role_description character varying(4000),
    type_of_responsibility_role_private_code character varying(255),
    role_description                character varying(4000),
    operator_ref                    boolean,
    organisation_imported_id        character varying(255),
    organisation_external           boolean,
    organisation_netex_class        character varying(255),
    company_number                  character varying(255),
    organisation_name               character varying(255),
    organisation_short_name         character varying(255),
    organisation_legal_name         character varying(255),
    organisation_types              character varying(255),
    contact_person                  character varying(255),
    email                           character varying(255),
    phone                           character varying(255),
    fax                             character varying(255),
    url                             character varying(1000),
    further_details                 character varying(4000),
    PRIMARY KEY (parking_id, role_order)
);

ALTER TABLE ONLY parking_responsibility_roles
    ADD CONSTRAINT fk_parking_responsibility_roles_parking_id FOREIGN KEY (parking_id) REFERENCES parking (id);
