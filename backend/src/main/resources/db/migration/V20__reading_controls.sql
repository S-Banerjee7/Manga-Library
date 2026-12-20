-- A personal entry may exist without a catalogue ID. Keep existing catalogue marks intact.
ALTER TABLE entries
  ADD local_bookmark BOOLEAN NOT NULL DEFAULT FALSE,
  ADD status_since DATETIME(6) NULL;
-- Refresh the reader-specific command menu on the next active delivery cycle.
UPDATE telegram_links SET menu_set=FALSE WHERE chat_id IS NOT NULL;
