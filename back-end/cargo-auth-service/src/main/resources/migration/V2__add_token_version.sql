-- Existing development databases must execute this migration once before starting the refactored services.
ALTER TABLE user_account
  ADD COLUMN token_version BIGINT NOT NULL DEFAULT 0 AFTER status;
