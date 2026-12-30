CREATE TABLE stock_transfers (
                                 id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                 transfer_number VARCHAR(30) NOT NULL UNIQUE,
                                 from_warehouse BIGINT NOT NULL REFERENCES warehouses(id),
                                 to_warehouse   BIGINT NOT NULL REFERENCES warehouses(id),
                                 status         VARCHAR(15) NOT NULL DEFAULT 'REQUESTED'
                                     CHECK (status IN ('REQUESTED','APPROVED','PICKING','IN_TRANSIT','RECEIVED','CLOSED','CANCELLED')),
                                 requested_by   BIGINT REFERENCES users(id),
                                 approved_by    BIGINT REFERENCES users(id),
                                 created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
                                 updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
                                 CONSTRAINT chk_transfer_diff_wh CHECK (from_warehouse <> to_warehouse)
);

CREATE TABLE transfer_items (
                                id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                transfer_id  BIGINT NOT NULL REFERENCES stock_transfers(id),
                                product_id   BIGINT NOT NULL REFERENCES products(id),
                                quantity     INT NOT NULL CHECK (quantity > 0),
                                received_qty INT NOT NULL DEFAULT 0 CHECK (received_qty >= 0),
                                damaged_qty  INT NOT NULL DEFAULT 0 CHECK (damaged_qty >= 0),
                                UNIQUE (transfer_id, product_id)
);

CREATE INDEX idx_transfer_status ON stock_transfers (status, from_warehouse, to_warehouse);