-- Unknown historical offsets stay unknown.
ALTER TABLE history ADD report_day DATE, ADD report_zone VARCHAR(80),
 ADD event_uid CHAR(36), ADD session_uid CHAR(36), ADD reverses CHAR(36),
 ADD UNIQUE KEY history_event(entry_id,event_uid),
 ADD KEY session_events(entry_id,session_uid,id);
CREATE TABLE rereads (
 entry_id BIGINT NOT NULL, uid CHAR(36) NOT NULL, edition_key VARCHAR(100) NOT NULL,
 start_label VARCHAR(100) NOT NULL, current_label VARCHAR(100) NOT NULL,
 original_target VARCHAR(100) NOT NULL, target VARCHAR(100) NOT NULL,
 full_pass BOOLEAN NOT NULL, eligible BOOLEAN NOT NULL DEFAULT FALSE,
 phase ENUM('active','paused','full','partial','abandoned') NOT NULL,
 started DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), closed DATETIME(6),
 open_slot TINYINT DEFAULT 1, CHECK(open_slot <=> IF(phase IN ('active','paused'),1,NULL)),
 PRIMARY KEY(entry_id,uid), UNIQUE KEY one_open_pass(entry_id,open_slot),
 FOREIGN KEY(entry_id) REFERENCES entries(id) ON DELETE CASCADE
) ENGINE=InnoDB;
