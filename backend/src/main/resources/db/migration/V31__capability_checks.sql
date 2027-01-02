CREATE TABLE code_limits (
 bucket CHAR(64) PRIMARY KEY, started DATETIME NOT NULL, issued DATETIME NOT NULL,
 requests INT NOT NULL, failures INT NOT NULL DEFAULT 0, INDEX(issued)
) ENGINE=InnoDB;
ALTER TABLE model_routes ADD free_account BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE model_routes SET free_account=1 WHERE reviewed IS NOT NULL;
CREATE TABLE route_checks (
 provider VARCHAR(16) NOT NULL, model VARCHAR(140) COLLATE utf8mb4_bin NOT NULL,
 capability VARCHAR(16) NOT NULL, result VARCHAR(64) NOT NULL, checked DATETIME NOT NULL,
 PRIMARY KEY(provider,model,capability)
) ENGINE=InnoDB;
CREATE TABLE lily_features (
 capability VARCHAR(24) PRIMARY KEY, enabled BOOLEAN NOT NULL DEFAULT FALSE, revision BIGINT NOT NULL DEFAULT 0,
 tested DATETIME, passed BOOLEAN NOT NULL DEFAULT FALSE, outcome VARCHAR(80)
) ENGINE=InnoDB;
INSERT INTO lily_features(capability) VALUES ('Vision'),('Documents'),('PDF'),('OCR');
CREATE TABLE lily_feature_events (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, capability VARCHAR(24) NOT NULL, actor BIGINT,
 outcome VARCHAR(80) NOT NULL, created DATETIME DEFAULT CURRENT_TIMESTAMP, INDEX(created)
) ENGINE=InnoDB;
