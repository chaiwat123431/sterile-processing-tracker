CREATE TABLE washer_load (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    machine_id varchar(31) NOT NULL REFERENCES machine,
    status     varchar(20) NOT NULL CHECK (status IN ('OPEN', 'STARTED', 'PASSED', 'FAILED', 'ABORTED')),
    started_at timestamptz,
    version    bigint      NOT NULL,
    CHECK ((status = 'OPEN') = (started_at IS NULL))
);

CREATE UNIQUE INDEX washer_load_one_started_per_machine ON washer_load (machine_id) WHERE status = 'STARTED';

-- One column per round, so a set cannot be in two loads.
ALTER TABLE reprocessing_round
    ADD COLUMN washer_load_id bigint REFERENCES washer_load,
    ADD COLUMN version bigint NOT NULL DEFAULT 0;

CREATE INDEX reprocessing_round_washer_load ON reprocessing_round (washer_load_id);

CREATE TABLE cycle_record (
    cycle_id         varchar(64) PRIMARY KEY,
    machine_id       varchar(31) NOT NULL REFERENCES machine,
    washer_load_id   bigint UNIQUE REFERENCES washer_load,
    cycle_started_at timestamptz NOT NULL,
    result           varchar(10) NOT NULL CHECK (result IN ('PASS', 'FAIL')),
    content          jsonb       NOT NULL,
    received_at      timestamptz NOT NULL
);
