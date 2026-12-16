CREATE TABLE telegram_links (
  owner BIGINT PRIMARY KEY,
  chat_id BIGINT UNIQUE,
  code_hash CHAR(64) CHARACTER SET ascii UNIQUE,
  expires DATETIME,
  remove_entry BIGINT,
  remove_revision BIGINT,
  remove_nonce CHAR(32) CHARACTER SET ascii COLLATE ascii_bin,
  remove_until DATETIME,
  FOREIGN KEY(owner) REFERENCES accounts(id) ON DELETE CASCADE
);

CREATE TABLE telegram_updates (
  bot_id BIGINT NOT NULL,
  update_id BIGINT NOT NULL,
  received DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(bot_id, update_id),
  INDEX(received)
);
