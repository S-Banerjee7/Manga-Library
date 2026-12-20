-- Leave the unknown origin and date of older accounts unset.
ALTER TABLE accounts ADD joined_via VARCHAR(12), ADD joined_on DATETIME(6);
CREATE TABLE account_departures (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, username VARCHAR(80) NOT NULL,
 joined_via VARCHAR(12), joined_on DATETIME(6), deleted_on DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;
ALTER TABLE notifications ADD departure_id BIGINT;
