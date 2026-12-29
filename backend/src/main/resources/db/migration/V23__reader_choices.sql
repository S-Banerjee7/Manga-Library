-- Keep the last explicit combination while Full Library is active.
ALTER TABLE lily_preferences
    ADD saved_alerts INT NOT NULL DEFAULT 0,
    ADD alert_revision BIGINT NOT NULL DEFAULT 0;
-- The first personal name is private. No historical name can be inferred after a rename.
ALTER TABLE entries ADD original_title VARCHAR(500) NULL;
