CREATE TABLE trusted_device (
 owner BIGINT PRIMARY KEY, digest CHAR(64) NOT NULL UNIQUE, login_version BIGINT NOT NULL,
 expires DATETIME NOT NULL, FOREIGN KEY(owner) REFERENCES accounts(id) ON DELETE CASCADE
) ENGINE=InnoDB;
CREATE TABLE backup_schedule (
 id INT PRIMARY KEY, enabled BOOLEAN NOT NULL DEFAULT FALSE,
 completed_month CHAR(7), retry_after DATETIME
) ENGINE=InnoDB;
INSERT INTO backup_schedule(id) VALUES(1);
UPDATE telegram_links SET menu_set=false;
