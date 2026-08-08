-- 平台资源动作目录是所有租户 RBAC 矩阵的唯一来源
-- 删除资源、动作或资源动作关联已取消的授权；新关联不插入 role_permission，默认未选中
DELETE permission
FROM role_permission permission
LEFT JOIN permission_resource resource
  ON resource.resource_type = permission.resource_type
 AND resource.status = 'ACTIVE'
LEFT JOIN permission_action action
  ON action.action_code = permission.action_code
 AND action.status = 'ACTIVE'
LEFT JOIN permission_resource_action resource_action
  ON resource_action.resource_type = permission.resource_type
 AND resource_action.action_code = permission.action_code
WHERE resource.resource_type IS NULL
   OR action.action_code IS NULL
   OR resource_action.resource_type IS NULL;
