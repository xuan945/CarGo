ALTER TABLE sales_lead
    ADD COLUMN contact_name VARCHAR(100) NULL AFTER lead_type,
    ADD COLUMN mobile VARCHAR(24) NULL AFTER contact_name;

-- 历史密文不再保留；旧线索的联系方式将置为空，后续可由业务补录。
UPDATE sales_lead
SET contact_name = COALESCE(contact_name, ''),
    mobile = COALESCE(mobile, '');

ALTER TABLE sales_lead
    DROP INDEX idx_lead_mobile_hash,
    DROP COLUMN contact_name_ciphertext,
    DROP COLUMN mobile_ciphertext,
    DROP COLUMN mobile_hash,
    MODIFY COLUMN contact_name VARCHAR(100) NOT NULL,
    MODIFY COLUMN mobile VARCHAR(24) NOT NULL;
