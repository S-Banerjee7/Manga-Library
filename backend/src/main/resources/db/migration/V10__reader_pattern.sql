-- Private, optional chapter URL pattern. Shared release feeds never store it.
ALTER TABLE entries ADD COLUMN reader_pattern TEXT NULL;
