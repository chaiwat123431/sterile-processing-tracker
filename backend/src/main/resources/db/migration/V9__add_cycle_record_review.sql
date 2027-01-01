ALTER TABLE cycle_record
    ADD COLUMN reviewed_at timestamptz,
    ADD COLUMN reviewed_by_id bigint REFERENCES app_user,
    ADD COLUMN review_reason varchar(500),
    ADD CONSTRAINT cycle_record_review_complete
        CHECK (num_nonnulls(reviewed_at, reviewed_by_id, review_reason) IN (0, 3)),
    ADD CONSTRAINT cycle_record_review_unmatched CHECK (reviewed_at IS NULL OR washer_load_id IS NULL);
