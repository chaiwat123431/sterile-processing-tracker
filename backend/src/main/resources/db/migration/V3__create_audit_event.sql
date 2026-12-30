CREATE TABLE audit_event (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id      bigint      NOT NULL REFERENCES app_user,
    action       varchar(50) NOT NULL,
    entity_type  varchar(50) NOT NULL,
    entity_id    varchar(50) NOT NULL,
    before_state jsonb,
    after_state  jsonb       NOT NULL,
    reason       varchar(500),
    occurred_at  timestamptz NOT NULL
);

CREATE INDEX audit_event_entity ON audit_event (entity_type, entity_id);

CREATE FUNCTION refuse_audit_change() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_event is append-only, % is not allowed', TG_OP;
END;
$$ LANGUAGE plpgsql;

-- TRUNCATE is included because it would empty the table without a DELETE.
CREATE TRIGGER audit_event_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE ON audit_event
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_audit_change();
