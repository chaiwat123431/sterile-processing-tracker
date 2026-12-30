CREATE TABLE instrument_set (
    id      bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    barcode varchar(40)  NOT NULL UNIQUE,
    name    varchar(100) NOT NULL,
    state   varchar(20)  NOT NULL CHECK (state IN ('DECONTAMINATION', 'WASHING', 'INSPECTION',
                                                   'STERILIZATION', 'STORAGE', 'IN_USE', 'QUARANTINE')),
    version bigint       NOT NULL
);

CREATE TABLE reprocessing_round (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    set_id       bigint      NOT NULL REFERENCES instrument_set,
    round_number integer     NOT NULL,
    started_at   timestamptz NOT NULL,
    UNIQUE (set_id, round_number)
);
