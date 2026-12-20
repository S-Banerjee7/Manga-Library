-- Leave the unknown origin and date of older accounts unset.
ALTER TABLE accounts ADD joined_via VARCHAR(12), ADD joined_on DATETIME(6);
CREATE TABLE account_departures (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, username VARCHAR(80) NOT NULL,
 joined_via VARCHAR(12), joined_on DATETIME(6), deleted_on DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;
ALTER TABLE notifications ADD departure_id BIGINT;

-- Public UUIDs survive provider changes. Existing numeric foreign keys remain valid.
ALTER TABLE catalogue ADD edition_uid CHAR(36),
 ADD UNIQUE KEY edition_uid_key(edition_uid), ADD last_failure DATETIME;
-- Backfill with a deterministic namespace for the old signed IDs, including replicas.
UPDATE catalogue SET edition_uid=LOWER(CONCAT('00000000-0000-4000-',LEFT(LPAD(HEX(id),16,'0'),4),'-',RIGHT(LPAD(HEX(id),16,'0'),12)));
CREATE TABLE edition_redirects (
 old_uid CHAR(36) PRIMARY KEY, manga BIGINT NOT NULL,
 FOREIGN KEY(manga) REFERENCES catalogue(id) ON DELETE CASCADE
) ENGINE=InnoDB;
CREATE TABLE catalogue_options (
 id INT PRIMARY KEY, combine_mu BOOLEAN NOT NULL DEFAULT FALSE, kitsu BOOLEAN NOT NULL DEFAULT FALSE
) ENGINE=InnoDB;
INSERT INTO catalogue_options(id) VALUES(1);

ALTER TABLE accounts ADD mail_topics INT NOT NULL DEFAULT 0, ADD chat_topics INT NOT NULL DEFAULT 0,
 ADD mail_year INT NOT NULL DEFAULT 0;
ALTER TABLE telegram_links ADD chat_year INT NOT NULL DEFAULT 0;
ALTER TABLE notifications ADD topic INT NOT NULL DEFAULT 0,
 ADD mail_ok BOOLEAN NOT NULL DEFAULT TRUE, ADD chat_ok BOOLEAN NOT NULL DEFAULT TRUE;
UPDATE accounts SET mail_topics=IF(email_general,64,0),chat_topics=IF(general_lily,64,0);
UPDATE telegram_links SET menu_set=false;

-- Keep each provider identifier separate from the immutable edition identity.
CREATE TABLE edition_sources (
 manga BIGINT NOT NULL, provider VARCHAR(12) NOT NULL, remote_key VARCHAR(64) NOT NULL,
 PRIMARY KEY(manga,provider), INDEX source_lookup(provider,remote_key),
 FOREIGN KEY(manga) REFERENCES catalogue(id) ON DELETE CASCADE
) ENGINE=InnoDB;
INSERT INTO edition_sources(manga,provider,remote_key)
 SELECT id,'mb',CAST(id AS CHAR) FROM catalogue WHERE id>0;
INSERT INTO edition_sources(manga,provider,remote_key)
 SELECT id,'mu',COALESCE(NULLIF(mu_id,''),LOWER(CONV(-id,10,36))) FROM catalogue WHERE id<0 OR mu_id IS NOT NULL;

-- Null means no browser has identified this account's zone yet.
ALTER TABLE accounts ADD reader_zone VARCHAR(80);
UPDATE accounts SET reader_zone='Asia/Kolkata' WHERE role='ADMIN';
