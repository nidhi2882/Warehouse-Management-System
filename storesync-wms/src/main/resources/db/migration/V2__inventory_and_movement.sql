CREATE TABLE inventory (
                           id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                           product_id   BIGINT NOT NULL REFERENCES products(id),
                           warehouse_id BIGINT NOT NULL REFERENCES warehouses(id),
                           location_id  BIGINT NOT NULL REFERENCES storage_locations(id),
                           on_hand      INT NOT NULL DEFAULT 0,
                           reserved     INT NOT NULL DEFAULT 0,
                           version      BIGINT NOT NULL DEFAULT 0,
                           updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
                           UNIQUE (product_id, location_id),
                           CONSTRAINT chk_on_hand_nonneg CHECK (on_hand >= 0),
                           CONSTRAINT chk_reserved_valid CHECK (reserved >= 0 AND reserved <= on_hand)
);

CREATE INDEX idx_inventory_product_wh ON inventory (product_id, warehouse_id);

CREATE TABLE stock_movement (
                                id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                product_id     BIGINT NOT NULL REFERENCES products(id),
                                warehouse_id   BIGINT NOT NULL REFERENCES warehouses(id),
                                from_location  BIGINT REFERENCES storage_locations(id),
                                to_location    BIGINT REFERENCES storage_locations(id),
                                quantity       INT NOT NULL,
                                movement_type  VARCHAR(30) NOT NULL
                                    CHECK (movement_type IN ('RECEIVE','PUTAWAY','RESERVE','RELEASE',
                                                             'PICK','DEDUCT','ADJUST','TRANSFER_OUT','TRANSFER_IN')),
                                reason         VARCHAR(255),
                                reference_type VARCHAR(30),
                                reference_id   BIGINT,
                                performed_by   BIGINT REFERENCES users(id),
                                created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_movement_product ON stock_movement (product_id, created_at);
CREATE INDEX idx_movement_warehouse ON stock_movement (warehouse_id, created_at);