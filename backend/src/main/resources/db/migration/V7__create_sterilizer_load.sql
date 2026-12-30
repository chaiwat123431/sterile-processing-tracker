CREATE TABLE sterilizer_load (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    machine_id       varchar(31) NOT NULL REFERENCES machine,
    status           varchar(20) NOT NULL CHECK (status IN ('OPEN', 'STARTED', 'PASSED', 'FAILED')),
    indicator_result varchar(10) CHECK (indicator_result IN ('PENDING', 'PASS', 'FAIL')),
    started_at       timestamptz,
    version          bigint      NOT NULL,
    CHECK ((status = 'OPEN') = (started_at IS NULL)),
    CONSTRAINT sterilizer_load_indicator CHECK ((status = 'PASSED') = (indicator_result IS NOT NULL))
);

CREATE UNIQUE INDEX sterilizer_load_one_started_per_machine ON sterilizer_load (machine_id) WHERE status = 'STARTED';

ALTER TABLE reprocessing_round
    ADD COLUMN inspection_result varchar(10) CHECK (inspection_result IN ('PASS', 'FAIL')),
    ADD COLUMN sterilizer_load_id bigint REFERENCES sterilizer_load,
    ADD COLUMN case_reference varchar(20),
    ADD COLUMN used_at timestamptz,
    -- IS NOT DISTINCT FROM also refuses a missing inspection, which = would let through.
    ADD CONSTRAINT round_sterilized_after_inspection
        CHECK (sterilizer_load_id IS NULL OR inspection_result IS NOT DISTINCT FROM 'PASS'),
    ADD CONSTRAINT round_used_after_sterilization
        CHECK (case_reference IS NULL OR sterilizer_load_id IS NOT NULL),
    ADD CONSTRAINT round_case_reference_format CHECK (case_reference ~ '^CASE-[0-9]{4}$'),
    ADD CONSTRAINT round_use_complete CHECK ((case_reference IS NULL) = (used_at IS NULL));

CREATE INDEX reprocessing_round_sterilizer_load ON reprocessing_round (sterilizer_load_id);
