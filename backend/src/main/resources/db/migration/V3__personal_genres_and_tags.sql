-- NULL follows the provider. An empty string is a deliberate empty selection.
ALTER TABLE entries
    ADD COLUMN genre_override TEXT DEFAULT NULL,
    ADD COLUMN tag_override TEXT DEFAULT NULL;

CREATE VIEW library_labels AS
 SELECT e.id AS entry_id, e.owner,
        COALESCE(e.genre_override,c.genres,'') AS genres,
        COALESCE(e.tag_override,c.tags,'') AS tags
 FROM entries e LEFT JOIN catalogue c ON c.id=e.manga;
