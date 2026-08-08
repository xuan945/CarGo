ALTER TABLE sales_lead
    ADD COLUMN vehicle_type VARCHAR(20) NOT NULL DEFAULT 'NEW' AFTER vehicle_id;
