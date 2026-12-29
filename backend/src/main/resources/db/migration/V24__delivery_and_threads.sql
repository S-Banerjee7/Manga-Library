-- parent remains the page anchor for the entire discussion.
ALTER TABLE comments ADD reply_to BIGINT NULL,
  ADD CONSTRAINT fk_reply_target FOREIGN KEY(reply_to) REFERENCES comments(id) ON DELETE SET NULL;
ALTER TABLE accounts ADD chat_chapters BOOLEAN NOT NULL DEFAULT TRUE;
