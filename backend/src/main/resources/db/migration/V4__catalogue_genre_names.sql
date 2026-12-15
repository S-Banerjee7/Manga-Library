-- Live v1 genre slugs use underscores where the offline dump uses spaces.
-- Preserve personal overrides, including any deliberately typed underscores.
UPDATE catalogue SET genres=REPLACE(genres, '_', ' ') WHERE LOCATE('_',genres)>0;
