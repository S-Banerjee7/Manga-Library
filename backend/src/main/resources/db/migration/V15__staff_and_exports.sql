CREATE TABLE staff_events (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, actor_id BIGINT NOT NULL, action VARCHAR(30) NOT NULL,
 flag_id BIGINT NOT NULL, created DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;
ALTER TABLE telegram_links ADD export_nonce CHAR(64), ADD export_type VARCHAR(8), ADD export_until DATETIME;
UPDATE telegram_links SET menu_set=false;
