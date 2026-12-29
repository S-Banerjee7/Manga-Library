-- Legacy inbox and mail subscriptions keep their scope until the reader edits lists.
ALTER TABLE lily_preferences ADD shared_lists BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE entries ADD alerts_excluded BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE accounts ADD welcome_edition SMALLINT UNSIGNED NOT NULL DEFAULT 1;
ALTER TABLE notifications ADD reply_id BIGINT NULL, ADD reply_series BIGINT NULL;
-- Old messages could contain a login name. Their original reply id was never recorded.
UPDATE notifications SET message='A reader replied to your comment' WHERE topic=64;
