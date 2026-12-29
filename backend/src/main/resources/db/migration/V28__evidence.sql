ALTER TABLE catalogue ADD COLUMN reviewed_fields INT NOT NULL DEFAULT 0;
ALTER TABLE moriarty_reader ADD COLUMN reset_day DATE, ADD COLUMN reset_at_count INT NOT NULL DEFAULT 0;
ALTER TABLE moriarty_control ADD COLUMN review_reserve INT NOT NULL DEFAULT 0;
CREATE TABLE moriarty_cases (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, batch CHAR(36) NOT NULL, actor BIGINT NOT NULL,
 edition CHAR(36) NOT NULL, field_name VARCHAR(20) NOT NULL, evidence VARCHAR(180) NOT NULL,
 previous_value MEDIUMTEXT, approved_value MEDIUMTEXT, was_pinned BOOLEAN NOT NULL,
 approved DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), undone DATETIME(6),
 INDEX(edition,field_name,id), INDEX(batch)
) ENGINE=InnoDB;
CREATE TABLE chapter_evidence (
 edition CHAR(36) NOT NULL, source_key VARCHAR(60) NOT NULL,
 series CHAR(36) NOT NULL, label VARCHAR(100) COLLATE utf8mb4_bin NOT NULL,
 chapter_id CHAR(36), observed DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(edition,source_key,series,label)
) ENGINE=InnoDB;
