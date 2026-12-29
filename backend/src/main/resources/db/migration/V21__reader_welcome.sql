-- Existing accounts keep NULL. New registrations explicitly opt in at creation.
ALTER TABLE accounts ADD welcome_step TINYINT UNSIGNED NULL;
