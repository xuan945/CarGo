INSERT INTO permission_action (action_code, name, description, status)
VALUES ('UNPUBLISH', '下架', '将已发布活动下架为草稿', 'ACTIVE')
ON DUPLICATE KEY UPDATE name = VALUES(name), description = VALUES(description), status = 'ACTIVE';

INSERT INTO permission_resource (resource_type, name, owner_service, description, abac_protected, status)
VALUES
    ('flash_sale', '新车秒杀活动', 'cargo-flash-sale-service', '秒杀活动草稿与发布管理', 1, 'ACTIVE'),
    ('flash_sale_order', '秒杀订单记录', 'cargo-flash-sale-service', '秒杀交易订单后台读取', 0, 'ACTIVE')
ON DUPLICATE KEY UPDATE name = VALUES(name), owner_service = VALUES(owner_service),
    description = VALUES(description), abac_protected = VALUES(abac_protected), status = 'ACTIVE';

INSERT IGNORE INTO permission_resource_action (resource_type, action_code)
VALUES
    ('auction', 'CREATE'), ('auction', 'READ'), ('auction', 'UPDATE'), ('auction', 'PUBLISH'), ('auction', 'UNPUBLISH'), ('auction', 'DELETE'),
    ('auction_bid', 'BID'), ('auction_bid', 'READ'),
    ('flash_sale', 'CREATE'), ('flash_sale', 'READ'), ('flash_sale', 'UPDATE'), ('flash_sale', 'PUBLISH'), ('flash_sale', 'UNPUBLISH'), ('flash_sale', 'DELETE'),
    ('flash_sale_order', 'READ');

INSERT IGNORE INTO role_permission (tenant_id, role_id, resource_type, action_code)
SELECT DISTINCT binding.tenant_id, role.id, resource_action.resource_type, resource_action.action_code
FROM tenant_role_binding binding
JOIN role ON role.id = binding.role_id
JOIN permission_resource_action resource_action
  ON resource_action.resource_type IN ('auction', 'auction_bid', 'flash_sale', 'flash_sale_order')
JOIN permission_resource resource
  ON resource.resource_type = resource_action.resource_type AND resource.status = 'ACTIVE'
JOIN permission_action action
  ON action.action_code = resource_action.action_code AND action.status = 'ACTIVE'
WHERE binding.status = 'ACTIVE'
  AND role.code IN ('TENANT_SUPER_ADMIN', 'PLATFORM_SUPER_ADMIN');
