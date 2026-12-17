ALTER TABLE history ADD origin VARCHAR(16);
ALTER TABLE telegram_links ADD pending_title VARCHAR(500), ADD backup_nonce CHAR(32), ADD backup_until DATETIME;
UPDATE telegram_links SET menu_set=false;
