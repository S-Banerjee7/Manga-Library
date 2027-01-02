CREATE TABLE review_jobs (
 owner BIGINT PRIMARY KEY, run_key CHAR(36) NOT NULL UNIQUE, first_item INT NOT NULL,
 whole_list BOOLEAN NOT NULL, touched DATETIME NOT NULL,
 FOREIGN KEY(owner) REFERENCES accounts(id) ON DELETE CASCADE
) ENGINE=InnoDB;
CREATE TABLE review_steps (
 run_key CHAR(36) NOT NULL, ordinal_no INT NOT NULL, entry_id BIGINT NOT NULL,
 entry_revision BIGINT NOT NULL, evidence MEDIUMTEXT,
 PRIMARY KEY(run_key,ordinal_no), FOREIGN KEY(run_key) REFERENCES review_jobs(run_key) ON DELETE CASCADE
) ENGINE=InnoDB;
CREATE TABLE lily_report_settings (
 owner BIGINT PRIMARY KEY, enabled BOOLEAN NOT NULL, hour_local INT NOT NULL,
 revision BIGINT NOT NULL, FOREIGN KEY(owner) REFERENCES accounts(id) ON DELETE CASCADE
) ENGINE=InnoDB;
CREATE TABLE lily_reports (
 owner BIGINT NOT NULL, report_day DATE NOT NULL, created DATETIME NOT NULL,
 connected INT NOT NULL, paused INT NOT NULL, faults INT NOT NULL,
 queued INT NOT NULL, uncertain INT NOT NULL, file_errors INT NOT NULL,
 PRIMARY KEY(owner,report_day), FOREIGN KEY(owner) REFERENCES accounts(id) ON DELETE CASCADE
) ENGINE=InnoDB;
