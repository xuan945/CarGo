ALTER TABLE vehicle
    DROP INDEX idx_vehicle_owner_user,
    DROP COLUMN owner_user_id;

ALTER TABLE pre_owned_vehicle
    DROP INDEX idx_pre_owned_vehicle_owner_user,
    DROP COLUMN owner_user_id;
