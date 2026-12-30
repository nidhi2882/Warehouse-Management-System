ALTER TABLE users
    ADD COLUMN token_version INT NOT NULL DEFAULT 0;

ALTER TABLE audit_logs
    ADD COLUMN warehouse_id BIGINT REFERENCES warehouses(id),
    ADD COLUMN correlation_id VARCHAR(64);
