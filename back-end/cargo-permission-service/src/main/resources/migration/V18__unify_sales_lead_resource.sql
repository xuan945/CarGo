-- 线索服务只使用 sales_lead 资源编码。
-- 保留历史角色授权和 ABAC 规则的关联数据，避免直接删除仍被规则或快照引用的实体。

-- 旧模型中尚未登记 sales_lead 时，直接将资源目录升级为新编码。
UPDATE permission_resource legacy
LEFT JOIN permission_resource canonical
  ON canonical.resource_type = 'sales_lead'
SET legacy.resource_type = 'sales_lead'
WHERE legacy.resource_type = 'lead'
  AND canonical.id IS NULL;

-- 将旧资源关联的动作并入 sales_lead，重复关联自然忽略。
INSERT IGNORE INTO permission_resource_action (resource_type, action_code)
SELECT 'sales_lead', legacy.action_code
FROM permission_resource_action legacy
JOIN permission_resource canonical
  ON canonical.resource_type = 'sales_lead'
WHERE legacy.resource_type = 'lead';

-- 已有角色的线索授权必须随资源编码一并迁移，避免升级后已有角色失去访问能力。
INSERT IGNORE INTO role_permission (tenant_id, role_id, resource_type, action_code)
SELECT legacy.tenant_id, legacy.role_id, 'sales_lead', legacy.action_code
FROM role_permission legacy
JOIN permission_resource_action canonical
  ON canonical.resource_type = 'sales_lead'
 AND canonical.action_code = legacy.action_code
WHERE legacy.resource_type = 'lead';

DELETE FROM role_permission
WHERE resource_type = 'lead';

DELETE FROM permission_resource_action
WHERE resource_type = 'lead';

-- 旧 ABAC 实体没有新实体时可安全改名，已存在新实体时只停用旧实体。
UPDATE permission_abac_entity legacy
LEFT JOIN permission_abac_entity canonical
  ON canonical.resource_type = 'sales_lead'
SET legacy.resource_type = 'sales_lead'
WHERE legacy.resource_type = 'lead'
  AND canonical.id IS NULL;

UPDATE permission_abac_entity legacy
JOIN permission_abac_entity canonical
  ON canonical.resource_type = 'sales_lead'
SET legacy.status = 'DISABLED',
    legacy.tenant_visible = 0
WHERE legacy.resource_type = 'lead';

-- 同名资源并存时，旧资源不再参与目录、RBAC 或 ABAC 决策。
UPDATE permission_resource
SET status = 'DISABLED'
WHERE resource_type = 'lead';
