ALTER TABLE flash_sale_campaign
    ADD COLUMN created_by BIGINT UNSIGNED NOT NULL DEFAULT 0 AFTER version;

UPDATE flash_sale_campaign
SET status = 'PUBLISHED'
WHERE status = 'ACTIVE';
