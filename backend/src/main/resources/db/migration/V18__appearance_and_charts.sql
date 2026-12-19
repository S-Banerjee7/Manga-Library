ALTER TABLE accounts ADD COLUMN accent VARCHAR(12) NOT NULL DEFAULT 'violet';
CREATE TABLE chart_settings (
  id INT PRIMARY KEY, sources VARCHAR(16) NOT NULL
) ENGINE=InnoDB;
INSERT INTO chart_settings VALUES(1,'mu,mb');
ALTER TABLE moderation_log ADD COLUMN series BIGINT NULL;
