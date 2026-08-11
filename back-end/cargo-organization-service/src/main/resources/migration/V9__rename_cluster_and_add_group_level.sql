-- 历史 GROUP 表示集团根节点，新模型中改用 CLUSTER
-- GROUP 从本版起专用于 STORE 下的小组
UPDATE organization
SET org_type = 'CLUSTER'
WHERE org_type = 'GROUP';
