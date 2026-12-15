CREATE TABLE accounts (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, username VARCHAR(80) NOT NULL UNIQUE,
 password_hash VARCHAR(100) NOT NULL, role VARCHAR(24) NOT NULL
) ENGINE=InnoDB;
CREATE TABLE catalogue (
 id BIGINT PRIMARY KEY, title VARCHAR(500) NOT NULL, aliases TEXT, format VARCHAR(30), genres TEXT, tags TEXT,
 authors TEXT, artists TEXT, summary MEDIUMTEXT, cover TEXT, url TEXT, published INT, publication VARCHAR(60),
 community DECIMAL(6,2), total INT, refreshed DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6),
 FULLTEXT(title,aliases,authors,artists,genres,tags,summary)
);
CREATE TABLE entries (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, owner BIGINT NOT NULL, title VARCHAR(500) NOT NULL, title_key VARCHAR(500) COLLATE utf8mb4_bin NOT NULL,
 manga BIGINT, chapter VARCHAR(100) NOT NULL DEFAULT '', position_num DECIMAL(30,12), rating DECIMAL(2,1),
 status VARCHAR(30) DEFAULT 'Unclassified', favorite BOOLEAN DEFAULT FALSE, notes TEXT, shelves TEXT,
 sync_state VARCHAR(20) DEFAULT 'queued', next_check DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6), attempts INT DEFAULT 0,
 revision BIGINT DEFAULT 0, added DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6), modified DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6), last_read DATETIME(6),
 UNIQUE(owner,title_key), UNIQUE(owner,manga), KEY(owner,status,modified), KEY(owner,rating), KEY(sync_state,next_check), FULLTEXT(title,notes),
 FOREIGN KEY(owner) REFERENCES accounts(id), FOREIGN KEY(manga) REFERENCES catalogue(id), CHECK(rating BETWEEN 1 AND 5 AND MOD(rating*10,5)=0)
);
CREATE TABLE history (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, entry_id BIGINT NOT NULL, previous VARCHAR(100) NOT NULL, current_label VARCHAR(100) NOT NULL,
 source VARCHAR(30) NOT NULL, happened DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6), prior_read DATETIME(6), undone BOOLEAN DEFAULT FALSE,
 FOREIGN KEY(entry_id) REFERENCES entries(id) ON DELETE CASCADE
);
CREATE TABLE chapters (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, entry_id BIGINT NOT NULL, label VARCHAR(100) COLLATE utf8mb4_bin NOT NULL,
 is_read BOOLEAN NOT NULL, sort_no INT NOT NULL, UNIQUE(entry_id,label), FOREIGN KEY(entry_id) REFERENCES entries(id) ON DELETE CASCADE
);
CREATE TABLE jobs (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, owner BIGINT NOT NULL, state VARCHAR(20) NOT NULL, policy VARCHAR(20) NOT NULL,
 created DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6), total INT NOT NULL, processed INT DEFAULT 0, applied INT DEFAULT 0, skipped INT DEFAULT 0, failed INT DEFAULT 0,
 preserved INT DEFAULT 0, FOREIGN KEY(owner) REFERENCES accounts(id), KEY(state,id)
);
CREATE TABLE items (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, job BIGINT NOT NULL, raw_text TEXT NOT NULL, title VARCHAR(500) NOT NULL,
 chapter VARCHAR(100) NOT NULL, decision VARCHAR(20) NOT NULL, result VARCHAR(20) DEFAULT 'pending',
 entry_id BIGINT, prior_label VARCHAR(100), after_revision BIGINT, KEY(job,result,id),
 FOREIGN KEY(job) REFERENCES jobs(id)
);
CREATE TABLE feedback (
 owner BIGINT NOT NULL, manga BIGINT NOT NULL, reaction VARCHAR(20) NOT NULL, PRIMARY KEY(owner,manga),
 FOREIGN KEY(owner) REFERENCES accounts(id), FOREIGN KEY(manga) REFERENCES catalogue(id)
);
