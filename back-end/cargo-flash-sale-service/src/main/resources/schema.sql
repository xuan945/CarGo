CREATE TABLE IF NOT EXISTS flash_sale_campaign (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL,
  organization_id BIGINT UNSIGNED NOT NULL,
  vehicle_id BIGINT UNSIGNED NOT NULL,
  title VARCHAR(128) NOT NULL,
  fixed_price DECIMAL(12,2) NOT NULL,
  total_stock INT UNSIGNED NOT NULL,
  sold_stock INT UNSIGNED NOT NULL DEFAULT 0,
  start_at DATETIME(3) NOT NULL,
  end_at DATETIME(3) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  version BIGINT NOT NULL DEFAULT 0,
  created_by BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY(id),
  KEY idx_flash_sale_active(status,start_at,end_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS flash_sale_order (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  order_no VARCHAR(64) NOT NULL,
  campaign_id BIGINT UNSIGNED NOT NULL,
  customer_user_id BIGINT UNSIGNED NOT NULL,
  fixed_price DECIMAL(12,2) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'RESERVED',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY(id),
  UNIQUE KEY uk_flash_sale_order_no(order_no),
  UNIQUE KEY uk_flash_sale_customer(campaign_id,customer_user_id),
  CONSTRAINT fk_flash_sale_order_campaign FOREIGN KEY(campaign_id) REFERENCES flash_sale_campaign(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
