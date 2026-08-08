CREATE TABLE IF NOT EXISTS auction (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    organization_id BIGINT UNSIGNED NOT NULL,
    pre_owned_vehicle_id BIGINT UNSIGNED NOT NULL,
    auction_no VARCHAR(64) NOT NULL,
    auction_type VARCHAR(20) NOT NULL DEFAULT 'ENGLISH',
    starting_price DECIMAL(18,2) NOT NULL,
    reserve_price DECIMAL(18,2) NOT NULL,
    min_increment DECIMAL(18,2) NOT NULL,
    start_at DATETIME(3) NOT NULL,
    end_at DATETIME(3) NOT NULL,
    extension_threshold_sec INT NOT NULL,
    extension_sec INT NOT NULL,
    current_price DECIMAL(18,2) NOT NULL,
    current_bidder_id BIGINT UNSIGNED NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    bid_version BIGINT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    created_by BIGINT UNSIGNED NOT NULL,
    submitted_by BIGINT UNSIGNED NULL,
    scheduled_by BIGINT UNSIGNED NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    active_vehicle_id BIGINT UNSIGNED GENERATED ALWAYS AS (
        CASE WHEN status IN ('SCHEDULED','RUNNING','SETTLING') THEN pre_owned_vehicle_id ELSE NULL END
    ) STORED,
    PRIMARY KEY (id),
    UNIQUE KEY uk_auction_no (auction_no),
    UNIQUE KEY uk_active_pre_owned_vehicle (active_vehicle_id),
    KEY idx_auction_org_status (tenant_id, organization_id, status),
    KEY idx_auction_status_end (status, end_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS auction_bid (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    auction_id BIGINT UNSIGNED NOT NULL,
    bid_no VARCHAR(64) NOT NULL,
    user_id BIGINT UNSIGNED NOT NULL,
    amount DECIMAL(18,2) NOT NULL,
    bid_version BIGINT NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    accepted_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_bid_no (bid_no),
    UNIQUE KEY uk_bid_idempotency (auction_id, user_id, idempotency_key),
    UNIQUE KEY uk_bid_version (auction_id, bid_version),
    KEY idx_auction_time (auction_id, accepted_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS auction_settlement (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    auction_id BIGINT UNSIGNED NOT NULL,
    winner_user_id BIGINT UNSIGNED NULL,
    winning_amount DECIMAL(18,2) NULL,
    result VARCHAR(20) NOT NULL,
    settled_at DATETIME(3) NOT NULL,
    confirmed_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_settlement_auction (auction_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS auction_audit_log (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT UNSIGNED NOT NULL,
    organization_id BIGINT UNSIGNED NOT NULL,
    actor_user_id BIGINT UNSIGNED NULL,
    auction_id BIGINT UNSIGNED NOT NULL,
    action VARCHAR(32) NOT NULL,
    request_id VARCHAR(64) NOT NULL,
    before_json JSON NULL,
    after_json JSON NULL,
    occurred_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_auction_audit (tenant_id, auction_id, occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS auction_outbox_event (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    event_id VARCHAR(64) NOT NULL,
    aggregate_id BIGINT UNSIGNED NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    payload_json JSON NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'NEW',
    retry_count INT NOT NULL DEFAULT 0,
    occurred_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    published_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_auction_event_id (event_id),
    KEY idx_auction_outbox_status (status, occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
