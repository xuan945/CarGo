ALTER TABLE auction_outbox_event
    ADD COLUMN published_at DATETIME(3) NULL AFTER occurred_at;
