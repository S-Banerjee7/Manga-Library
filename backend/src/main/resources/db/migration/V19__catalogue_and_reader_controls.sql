-- Leave the unknown origin and date of older accounts unset.
ALTER TABLE accounts ADD joined_via VARCHAR(12), ADD joined_on DATETIME(6);
CREATE TABLE account_departures (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, username VARCHAR(80) NOT NULL,
 joined_via VARCHAR(12), joined_on DATETIME(6), deleted_on DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;
ALTER TABLE notifications ADD departure_id BIGINT;

-- Public UUIDs survive provider changes. Existing numeric foreign keys remain valid.
ALTER TABLE catalogue ADD edition_uid CHAR(36) DEFAULT (UUID()) NOT NULL,
 ADD UNIQUE KEY edition_uid_key(edition_uid), ADD last_failure DATETIME;
CREATE TABLE edition_redirects (
 old_uid CHAR(36) PRIMARY KEY, manga BIGINT NOT NULL,
 FOREIGN KEY(manga) REFERENCES catalogue(id) ON DELETE CASCADE
) ENGINE=InnoDB;
CREATE TABLE catalogue_options (
 id INT PRIMARY KEY, combine_mu BOOLEAN NOT NULL DEFAULT FALSE, kitsu BOOLEAN NOT NULL DEFAULT FALSE
) ENGINE=InnoDB;
INSERT INTO catalogue_options(id) VALUES(1);
