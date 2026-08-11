-- 每个业务调用动作直接进入 Casbin，不再由权限中心归并到 UPDATE、PUBLISH 或 DELETE。
-- 新增目录动作不会写入 role_permission，既有角色必须由租户管理员主动选择授权。

INSERT INTO permission_action (action_code, name, description, status)
VALUES
    ('MOVE', '移动组织节点', '调整组织节点所属上级组织', 'ACTIVE'),
    ('FOLLOW', '跟进线索', '更新已分配销售线索的跟进状态', 'ACTIVE'),
    ('SCHEDULE', '排期拍卖', '调整拍卖活动的开始和结束时间', 'ACTIVE'),
    ('CONFIRM', '确认拍卖结果', '确认拍卖成交或流拍结果', 'ACTIVE')
ON DUPLICATE KEY UPDATE
    name = VALUES(name),
    description = VALUES(description),
    status = 'ACTIVE';

-- 只在对应资源已由业务建模器登记时补充资源动作关联。
INSERT IGNORE INTO permission_resource_action (resource_type, action_code)
SELECT resource_type, 'MOVE'
FROM permission_resource
WHERE resource_type = 'organization'
  AND status = 'ACTIVE';

INSERT IGNORE INTO permission_resource_action (resource_type, action_code)
SELECT resource_type, 'FOLLOW'
FROM permission_resource
WHERE resource_type = 'sales_lead'
  AND status = 'ACTIVE';

INSERT IGNORE INTO permission_resource_action (resource_type, action_code)
SELECT resource_type, 'SCHEDULE'
FROM permission_resource
WHERE resource_type = 'auction'
  AND status = 'ACTIVE';

INSERT IGNORE INTO permission_resource_action (resource_type, action_code)
SELECT resource_type, 'CONFIRM'
FROM permission_resource
WHERE resource_type = 'auction'
  AND status = 'ACTIVE';
