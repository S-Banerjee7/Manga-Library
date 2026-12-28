CREATE TABLE source_registry (
 source_key VARCHAR(32) PRIMARY KEY, edition_uid CHAR(36) NOT NULL, priority INT, link_url VARCHAR(1024), synopsis TEXT, INDEX(edition_uid,state), revision BIGINT NOT NULL DEFAULT 0, live_id BIGINT,
 state VARCHAR(16) NOT NULL DEFAULT 'draft', due DATETIME, checked DATETIME,
 problem VARCHAR(160), INDEX (state,due)
) ENGINE=InnoDB;
CREATE TABLE source_versions (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, source_key VARCHAR(32) NOT NULL, config_json MEDIUMTEXT NOT NULL,
 created DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, tested DATETIME, sample MEDIUMTEXT,
 INDEX(source_key,id), FOREIGN KEY(source_key) REFERENCES source_registry(source_key)
) ENGINE=InnoDB;
ALTER TABLE catalogue ADD managed_feed VARCHAR(65), ADD managed_link VARCHAR(1024), ADD managed_summary TEXT;

-- Establish observation prospectively. Never infer a missed job before this migration.
ALTER TABLE backup_schedule ADD observed_month CHAR(7), ADD last_gap VARCHAR(40);
