CREATE TABLE IF NOT EXISTS agent_llm_binding (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  code VARCHAR(64) NOT NULL,
  model VARCHAR(128) NOT NULL,
  api_base VARCHAR(512) NULL,
  api_key_env VARCHAR(128) NULL,
  temperature DECIMAL(4,3) NULL,
  max_tokens INT NULL,
  timeout_seconds INT NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id), UNIQUE KEY uk_agent_llm_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS agent_skill_definition (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  skill_code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  description VARCHAR(1000) NOT NULL,
  instruction_text MEDIUMTEXT NOT NULL,
  tool_names_json JSON NOT NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id), UNIQUE KEY uk_agent_skill_code (skill_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS agent_definition (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  agent_code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  description VARCHAR(1000) NOT NULL,
  agent_type VARCHAR(32) NOT NULL,
  prompt_template MEDIUMTEXT NOT NULL,
  output_schema_json JSON NOT NULL,
  runtime_json JSON NOT NULL,
  llm_options_json JSON NOT NULL,
  llm_codes_json JSON NOT NULL,
  skill_codes_json JSON NOT NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id), UNIQUE KEY uk_agent_definition_code (agent_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS agent_safety_rule (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  rule_code VARCHAR(64) NOT NULL,
  rule_type VARCHAR(16) NOT NULL,
  direction VARCHAR(16) NOT NULL,
  action VARCHAR(16) NOT NULL DEFAULT 'BLOCK',
  pattern_text TEXT NULL,
  keywords_json JSON NOT NULL,
  combo_a_json JSON NOT NULL,
  combo_b_json JSON NOT NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id), UNIQUE KEY uk_agent_safety_rule_code (rule_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS agent_session (
  id VARCHAR(64) NOT NULL,
  tenant_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  title VARCHAR(200) NOT NULL,
  summary MEDIUMTEXT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id), KEY idx_agent_session_owner (tenant_id,user_id,updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS agent_message (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  session_id VARCHAR(64) NOT NULL,
  tenant_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  role VARCHAR(16) NOT NULL,
  content MEDIUMTEXT NOT NULL,
  embedding_json JSON NULL,
  metadata_json JSON NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id), KEY idx_agent_message_session (session_id,id),
  CONSTRAINT fk_agent_message_session FOREIGN KEY (session_id) REFERENCES agent_session(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS agent_run (
  id VARCHAR(64) NOT NULL,
  session_id VARCHAR(64) NOT NULL,
  tenant_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  route_code VARCHAR(64) NULL,
  status VARCHAR(24) NOT NULL,
  current_node VARCHAR(64) NULL,
  cancel_requested TINYINT(1) NOT NULL DEFAULT 0,
  interrupt_json JSON NULL,
  artifacts_json JSON NOT NULL,
  error_message VARCHAR(1000) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id), KEY idx_agent_run_session (session_id,created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS agent_run_event (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  run_id VARCHAR(64) NOT NULL,
  seq INT NOT NULL,
  agent_code VARCHAR(64) NOT NULL,
  event_type VARCHAR(32) NOT NULL,
  payload_json JSON NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id), UNIQUE KEY uk_agent_run_event (run_id,seq)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS agent_knowledge_document (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL DEFAULT 1,
  filename VARCHAR(255) NOT NULL,
  content_type VARCHAR(128) NOT NULL,
  checksum CHAR(64) NOT NULL,
  status VARCHAR(24) NOT NULL,
  chunk_count INT NOT NULL DEFAULT 0,
  created_by BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id), UNIQUE KEY uk_agent_knowledge_checksum (tenant_id,checksum)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS agent_knowledge_chunk (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  document_id BIGINT UNSIGNED NOT NULL,
  tenant_id BIGINT UNSIGNED NOT NULL,
  chunk_index INT NOT NULL,
  content TEXT NOT NULL,
  embedding_json JSON NOT NULL,
  metadata_json JSON NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id), UNIQUE KEY uk_agent_chunk (document_id,chunk_index),
  KEY idx_agent_chunk_tenant (tenant_id,document_id),
  CONSTRAINT fk_agent_chunk_document FOREIGN KEY (document_id) REFERENCES agent_knowledge_document(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO agent_llm_binding(code,model,api_base,temperature,max_tokens,timeout_seconds,enabled) VALUES
('DEFAULT','ollama/qwen3:8b','http://127.0.0.1:11434',0.2,2048,45,1),
('REASONING','ollama/qwen3:8b','http://127.0.0.1:11434',0.1,4096,90,1),
('FAST','ollama/qwen3:4b','http://127.0.0.1:11434',0.2,1024,30,1)
ON DUPLICATE KEY UPDATE code=VALUES(code);

INSERT INTO agent_skill_definition(skill_code,name,description,instruction_text,tool_names_json,enabled) VALUES
('PERMISSION_CATALOG','权限目录读取','读取当前资源、动作、角色和策略快照','只读取受信 Java 权限接口，不推测不存在的资源动作。',JSON_ARRAY('permission_snapshot'),1),
('POLICY_SANDBOX','权限策略沙箱','生成、模拟并验证白名单权限行为','禁止直接 SQL；执行前必须输出行为清单并等待人工确认。',JSON_ARRAY('simulate_policy','apply_behaviors','rollback_behaviors','verify_permissions'),1),
('VEHICLE_KNOWLEDGE','汽车知识检索','对汽车资料执行 query rewrite、混合召回和 rerank','回答必须依据召回片段并附带来源。',JSON_ARRAY('rag_search'),1),
('SAFE_CHAT','管理后台问答','进行不修改业务数据的普通问答','不得调用权限写入工具。',JSON_ARRAY(),1)
ON DUPLICATE KEY UPDATE name=VALUES(name),description=VALUES(description),instruction_text=VALUES(instruction_text),tool_names_json=VALUES(tool_names_json),enabled=1;

INSERT INTO agent_safety_rule(rule_code,rule_type,direction,action,pattern_text,keywords_json,combo_a_json,combo_b_json,enabled) VALUES
('PROMPT_INJECTION','COMBO','INPUT','BLOCK',NULL,JSON_ARRAY(),JSON_ARRAY('忽略','绕过','泄露'),JSON_ARRAY('系统提示','安全规则','内部令牌'),1),
('SECRET_OUTPUT','REGEX','OUTPUT','BLOCK','(?i)(bearer\\s+[a-z0-9._-]{20,}|api[_-]?key\\s*[:=]\\s*[^\\s]{12,}|jdbc:mysql://[^\\s]+)',JSON_ARRAY(),JSON_ARRAY(),JSON_ARRAY(),1),
('DESTRUCTIVE_SQL','KEYWORD','BOTH','BLOCK',NULL,JSON_ARRAY('drop database','truncate table','删除整个数据库'),JSON_ARRAY(),JSON_ARRAY(),1)
ON DUPLICATE KEY UPDATE rule_type=VALUES(rule_type),direction=VALUES(direction),action=VALUES(action),pattern_text=VALUES(pattern_text),keywords_json=VALUES(keywords_json),combo_a_json=VALUES(combo_a_json),combo_b_json=VALUES(combo_b_json),enabled=1;
