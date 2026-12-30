ALTER TABLE sterilizer_load
    ADD COLUMN recalled_at timestamptz,
    ADD COLUMN recall_reason varchar(500),
    ADD CONSTRAINT sterilizer_load_recall_complete CHECK ((recalled_at IS NULL) = (recall_reason IS NULL)),
    ADD CONSTRAINT sterilizer_load_recall_after_pass CHECK (recalled_at IS NULL OR status = 'PASSED'),
    -- A FAIL must never be saved without its recall. IS DISTINCT FROM also handles a missing result.
    ADD CONSTRAINT sterilizer_load_fail_is_recalled
        CHECK (indicator_result IS DISTINCT FROM 'FAIL' OR recalled_at IS NOT NULL);

CREATE TABLE recalled_set (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    round_id        bigint      NOT NULL UNIQUE REFERENCES reprocessing_round,
    state_at_recall varchar(20) NOT NULL,
    round_at_recall integer     NOT NULL
);

CREATE FUNCTION refuse_recalled_set_change() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'recalled_set never changes, % is not allowed', TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER recalled_set_never_changes
    BEFORE UPDATE OR DELETE OR TRUNCATE ON recalled_set
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_recalled_set_change();
