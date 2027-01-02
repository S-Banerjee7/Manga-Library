ALTER TABLE moriarty_control
  ADD website BOOLEAN NOT NULL DEFAULT TRUE,
  ADD lily BOOLEAN NOT NULL DEFAULT TRUE,
  ADD professor BOOLEAN NOT NULL DEFAULT TRUE,
  ADD memory_minutes INT NOT NULL DEFAULT 120,
  ADD exchanges INT NOT NULL DEFAULT 20,
  ADD intelligence VARCHAR(12) NOT NULL DEFAULT 'Maximum',
  ADD quota_mode VARCHAR(12) NOT NULL DEFAULT 'Dynamic';
UPDATE moriarty_control SET reader_cap=1000,daily_cap=5000 WHERE revision=0 AND reader_cap=4 AND daily_cap=20;
ALTER TABLE moriarty_reader ALTER COLUMN external_ok SET DEFAULT TRUE;
CREATE TABLE model_routes(
 provider VARCHAR(16) NOT NULL,
 model VARCHAR(140) COLLATE utf8mb4_bin NOT NULL,
 priority INT NOT NULL DEFAULT 50,
 enabled BOOLEAN NOT NULL DEFAULT FALSE,
 reviewed DATETIME,
 retired BOOLEAN NOT NULL DEFAULT FALSE,
 specialty VARCHAR(24) NOT NULL DEFAULT 'General',
 ceiling INT NOT NULL DEFAULT 0,
 revision BIGINT NOT NULL DEFAULT 0,
 PRIMARY KEY(provider,model)
) ENGINE=InnoDB;
INSERT INTO model_routes(provider,model,specialty) VALUES
 ('groq','openai/gpt-oss-120b','Reasoning'),
 ('groq','qwen/qwen3.8-27b','General'),
 ('groq','openai/gpt-oss-20b','Fast'),
 ('cloudflare','@cf/zai-org/glm-4.7-flash','Fast'),
 ('cloudflare','@cf/google/gemma-4-26b-a4b-it','General'),
 ('cloudflare','@cf/openai/gpt-oss-120b','Reasoning'),
 ('openrouter','nvidia/nemotron-3.5-super-vl:free','General'),
 ('openrouter','nvidia/nemotron-3-ultra-550b-a55b:free','Reasoning'),
 ('openrouter','nvidia/nemotron-3.5-lightning:free','Fast'),
 ('openrouter','google/gemma-4-31b-it:free','Taste'),
 ('openrouter','google/gemma-4-26b-a4b-it:free','General');
CREATE TABLE model_calls(
 id BIGINT PRIMARY KEY AUTO_INCREMENT, actor BIGINT NOT NULL, provider VARCHAR(16) NOT NULL,
 model VARCHAR(140) NOT NULL, task VARCHAR(20) NOT NULL, channel VARCHAR(16) NOT NULL,
 opened DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), outcome VARCHAR(32) NOT NULL DEFAULT 'Running',
 elapsed_ms INT, input_tokens INT, output_tokens INT, INDEX(opened), INDEX(actor,opened)
) ENGINE=InnoDB;
CREATE TABLE background_art(
 surface VARCHAR(12) NOT NULL, variant VARCHAR(12) NOT NULL,
 content MEDIUMBLOB, x INT NOT NULL, y INT NOT NULL, shade INT NOT NULL,
 PRIMARY KEY(surface,variant)
) ENGINE=InnoDB;
