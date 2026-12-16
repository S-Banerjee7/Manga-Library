ALTER TABLE entries ADD edition VARCHAR(16);
CREATE TABLE prior_matches (
 entry_id BIGINT PRIMARY KEY, after_revision BIGINT NOT NULL, manga BIGINT, edition VARCHAR(16),
 sync_state VARCHAR(20), feed_override VARCHAR(65), source_url VARCHAR(1400), external_cover VARCHAR(600),
 FOREIGN KEY(entry_id) REFERENCES entries(id) ON DELETE CASCADE
);
CREATE TABLE comments (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, topic VARCHAR(75) NOT NULL, author BIGINT NOT NULL, parent BIGINT,
 body VARCHAR(2000) NOT NULL, spoiler BOOLEAN NOT NULL DEFAULT FALSE, removed BOOLEAN NOT NULL DEFAULT FALSE,
 created TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP(6), edited TIMESTAMP(6),
 INDEX(topic,parent,id),
 FOREIGN KEY(author) REFERENCES accounts(id), FOREIGN KEY(parent) REFERENCES comments(id)
);

-- Schedule existing matches with missing chapter counts for the normal throttled refresh.
UPDATE catalogue SET refreshed=timestampadd(day,-365,now())
 WHERE id>0 AND total IS NULL AND EXISTS(SELECT 1 FROM entries WHERE manga=catalogue.id);
