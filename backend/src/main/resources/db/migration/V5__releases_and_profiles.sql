ALTER TABLE accounts ADD display_name VARCHAR(70), ADD avatar MEDIUMTEXT;
ALTER TABLE catalogue ADD mu_id VARCHAR(15);
ALTER TABLE entries
 ADD summary_override TEXT, ADD publication_override VARCHAR(24),
 ADD external_cover VARCHAR(600), ADD source_url VARCHAR(1400), ADD feed_override VARCHAR(65);
CREATE TABLE artwork (
 entry_id BIGINT PRIMARY KEY, image MEDIUMTEXT NOT NULL,
 FOREIGN KEY(entry_id) REFERENCES entries(id) ON DELETE CASCADE
);
-- Move additional genres to tags before restricting each title to one genre.
UPDATE catalogue SET
 tags=CONCAT_WS(', ', TRIM(SUBSTRING(genres,LOCATE(',',genres)+1)),NULLIF(tags,'')),
 genres=TRIM(SUBSTRING_INDEX(genres,',',1)) WHERE LOCATE(',',genres)>0;
UPDATE entries e LEFT JOIN catalogue c ON c.id=e.manga SET
 e.tag_override=CONCAT_WS(', ',TRIM(SUBSTRING(e.genre_override,LOCATE(',',e.genre_override)+1)),NULLIF(COALESCE(e.tag_override,c.tags),'')),
 e.genre_override=TRIM(SUBSTRING_INDEX(e.genre_override,',',1)) WHERE LOCATE(',',e.genre_override)>0;
ALTER TABLE entries ADD CONSTRAINT single_genre CHECK (LOCATE(',',genre_override)=0);
CREATE TABLE release_feeds (
 feed_key VARCHAR(65) PRIMARY KEY, latest VARCHAR(100), releases MEDIUMTEXT,
 checked DATETIME, due DATETIME DEFAULT CURRENT_TIMESTAMP, problem VARCHAR(140),
 next_page INT, priority_at DATETIME, INDEX(due)
);
CREATE VIEW reading_sources AS
 SELECT e.id entry_id, e.owner account_id, COALESCE(e.feed_override,CONCAT('mu:',c.mu_id)) feed
 FROM entries e LEFT JOIN catalogue c ON c.id=e.manga;
