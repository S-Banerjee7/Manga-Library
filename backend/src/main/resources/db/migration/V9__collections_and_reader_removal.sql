-- Keep replies by other readers when the author of a parent comment is deleted.
ALTER TABLE comments MODIFY author BIGINT NULL;
CREATE TABLE collection_names (
 owner BIGINT NOT NULL, name VARCHAR(100) NOT NULL,
 PRIMARY KEY(owner,name), FOREIGN KEY(owner) REFERENCES accounts(id) ON DELETE CASCADE
);
