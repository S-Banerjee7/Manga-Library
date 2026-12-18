ALTER TABLE accounts
 ADD email_general BOOLEAN NOT NULL DEFAULT FALSE,
 ADD email_chapters VARCHAR(12) NOT NULL DEFAULT 'off',
 ADD email_notice_id BIGINT NOT NULL DEFAULT 0,
 ADD email_release_id BIGINT NOT NULL DEFAULT 0,
 ADD email_retry DATETIME;
