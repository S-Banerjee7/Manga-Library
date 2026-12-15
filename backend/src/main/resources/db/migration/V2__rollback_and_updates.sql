ALTER TABLE items ADD COLUMN expected_revision BIGINT, ADD KEY undo_chain(job,entry_id,after_revision);
CREATE TABLE updates_feed (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, manga BIGINT NOT NULL, before_total INT, after_total INT NOT NULL,
 detected DATETIME(6) DEFAULT CURRENT_TIMESTAMP(6), FOREIGN KEY(manga) REFERENCES catalogue(id), KEY(manga,detected)
);
