-- 车辆仅使用草稿和已发布两态；历史下架数据回退为草稿
UPDATE vehicle SET status = 'DRAFT' WHERE status = 'OFF_SHELF';
UPDATE pre_owned_vehicle SET status = 'DRAFT' WHERE status = 'OFF_SHELF';
