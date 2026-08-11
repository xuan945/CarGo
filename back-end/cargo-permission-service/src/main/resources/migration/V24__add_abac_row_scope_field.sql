ALTER TABLE abac_row_rule
    ADD COLUMN scope_field VARCHAR(64) NULL AFTER user_field;

UPDATE abac_row_rule
SET scope_field = user_field
WHERE scope_field IS NULL AND user_field IS NOT NULL;
