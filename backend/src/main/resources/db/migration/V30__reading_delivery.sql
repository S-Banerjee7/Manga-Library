-- Existing cursors still drain outstanding messages. New releases use independent channel claims.
ALTER TABLE lily_inbox ADD routed BOOLEAN NOT NULL DEFAULT FALSE, ADD web_visible BOOLEAN NOT NULL DEFAULT TRUE;
CREATE TABLE delivery_settings (
 name VARCHAR(80) PRIMARY KEY, value_json TEXT NOT NULL, revision BIGINT NOT NULL DEFAULT 1,
 reader BIGINT, FOREIGN KEY(reader) REFERENCES accounts(id) ON DELETE CASCADE
) ENGINE=InnoDB;
CREATE TABLE reading_delivery (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, owner BIGINT NOT NULL, channel VARCHAR(12) NOT NULL,
 kind VARCHAR(16) NOT NULL, event_key VARCHAR(192) COLLATE utf8mb4_bin NOT NULL,
 entry_id BIGINT, release_id BIGINT, notice_id BIGINT, slot TINYINT NOT NULL DEFAULT 0, binding CHAR(64), label VARCHAR(100), state VARCHAR(16) NOT NULL,
 created DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, due DATETIME NOT NULL,
 updated DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, attempts INT NOT NULL DEFAULT 0,
 duplicates INT NOT NULL DEFAULT 0, reason VARCHAR(80), priority INT NOT NULL DEFAULT 0,
 UNIQUE(owner,channel,slot,kind,event_key), INDEX(channel,state,due), INDEX(created),
 FOREIGN KEY(owner) REFERENCES accounts(id) ON DELETE CASCADE,
 FOREIGN KEY(entry_id) REFERENCES entries(id) ON DELETE CASCADE,
 FOREIGN KEY(release_id) REFERENCES lily_inbox(id) ON DELETE CASCADE
) ENGINE=InnoDB;
ALTER TABLE notifications ADD reading_event BOOLEAN NOT NULL DEFAULT FALSE, ADD web_visible BOOLEAN NOT NULL DEFAULT TRUE, ADD INDEX reading_pending(reading_event,web_visible,id);
