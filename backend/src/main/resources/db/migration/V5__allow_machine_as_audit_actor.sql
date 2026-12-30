ALTER TABLE audit_event
    ALTER COLUMN user_id DROP NOT NULL,
    ADD COLUMN machine_id varchar(31) REFERENCES machine,
    ADD CONSTRAINT audit_event_one_actor CHECK (num_nonnulls(user_id, machine_id) = 1);
