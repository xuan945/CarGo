INSERT INTO permission_action(action_code,name,description,status) VALUES
('USE','使用','使用管理后台 AI Agent','ACTIVE'),
('EXECUTE','执行','确认并执行 Agent 生成的权限行为清单','ACTIVE'),
('ADMIN','管理','管理 Agent、LLM、Skill、安全与知识库配置','ACTIVE')
ON DUPLICATE KEY UPDATE name=VALUES(name),description=VALUES(description),status='ACTIVE';

INSERT INTO permission_resource(resource_type,name,owner_service,description,abac_protected,status) VALUES
('ai_agent','AI Agent','cargo-agent-service','管理后台 Agent 会话、配置与权限工作流',0,'ACTIVE')
ON DUPLICATE KEY UPDATE name=VALUES(name),owner_service=VALUES(owner_service),description=VALUES(description),abac_protected=0,status='ACTIVE';

INSERT IGNORE INTO permission_resource_action(resource_type,action_code) VALUES
('ai_agent','USE'),('ai_agent','EXECUTE'),('ai_agent','ADMIN');

INSERT IGNORE INTO role_permission(tenant_id,role_id,resource_type,action_code)
SELECT binding.tenant_id,role.id,'ai_agent',action.action_code
FROM role
JOIN tenant_role_binding binding ON binding.role_id=role.id AND binding.status='ACTIVE'
JOIN permission_action action ON action.action_code IN ('USE','EXECUTE','ADMIN') AND action.status='ACTIVE'
WHERE role.code='TENANT_SUPER_ADMIN' AND role.status='ACTIVE' AND role.deleted_at IS NULL;

CREATE TABLE IF NOT EXISTS permission_agent_execution_journal (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  run_id VARCHAR(64) NOT NULL,
  tenant_id BIGINT UNSIGNED NOT NULL,
  actor_user_id BIGINT UNSIGNED NOT NULL,
  behavior_id VARCHAR(64) NOT NULL,
  sequence_no INT NOT NULL,
  operation VARCHAR(64) NOT NULL,
  request_json JSON NOT NULL,
  inverse_json JSON NOT NULL,
  status VARCHAR(24) NOT NULL,
  response_json JSON NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_permission_agent_behavior (tenant_id,run_id,behavior_id),
  KEY idx_permission_agent_rollback (tenant_id,run_id,status,sequence_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
