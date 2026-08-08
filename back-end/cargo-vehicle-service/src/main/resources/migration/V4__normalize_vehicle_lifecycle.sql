-- 车辆车源取消审核流程，仅保留草稿、发布、下架三种状态
UPDATE vehicle
SET status = 'DRAFT'
WHERE status IN ('PENDING_REVIEW', 'REJECTED');

UPDATE pre_owned_vehicle
SET status = 'DRAFT'
WHERE status IN ('PENDING_REVIEW', 'REJECTED');
