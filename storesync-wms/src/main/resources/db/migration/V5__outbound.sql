CREATE TABLE sales_orders (
                              id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                              order_number        VARCHAR(30) NOT NULL UNIQUE,
                              customer_id         BIGINT NOT NULL REFERENCES customers(id),
                              origin_warehouse_id BIGINT NOT NULL REFERENCES warehouses(id),  -- warehouse that received the order
                              status              VARCHAR(25) NOT NULL DEFAULT 'NEW'
                                  CHECK (status IN ('NEW','NEEDS_REVIEW','PROPOSED','APPROVED','PICKING',
                                                    'PACKED','READY_TO_SHIP','SHIPPED','CANCELLED')),
                              total_amount        NUMERIC(14,2) NOT NULL DEFAULT 0,
                              shipping_address    VARCHAR(255),
                              created_by          BIGINT REFERENCES users(id),
                              created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
                              updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE sales_order_items (
                                   id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                   order_id    BIGINT NOT NULL REFERENCES sales_orders(id),
                                   product_id  BIGINT NOT NULL REFERENCES products(id),
                                   quantity    INT NOT NULL CHECK (quantity > 0),
                                   unit_price  NUMERIC(12,2) NOT NULL,
                                   line_amount NUMERIC(14,2) NOT NULL,
                                   picked_qty  INT NOT NULL DEFAULT 0 CHECK (picked_qty >= 0),
                                   status      VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                                       CHECK (status IN ('PENDING','PROPOSED','NEEDS_MANUAL','APPROVED','PICKED','SHIPPED','CANCELLED'))
);

CREATE TABLE order_allocations (
                                   id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                   order_item_id  BIGINT NOT NULL REFERENCES sales_order_items(id),
                                   warehouse_id   BIGINT NOT NULL REFERENCES warehouses(id),
                                   allocated_qty  INT NOT NULL CHECK (allocated_qty > 0),
                                   status         VARCHAR(15) NOT NULL DEFAULT 'PROPOSED'
                                       CHECK (status IN ('PROPOSED','APPROVED','PICKED','SHIPPED','CANCELLED')),
                                   proposed_by    VARCHAR(10) NOT NULL DEFAULT 'SYSTEM'
                                       CHECK (proposed_by IN ('SYSTEM','MANAGER')),
                                   approved_by    BIGINT REFERENCES users(id),
                                   created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
                                   updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Ready-to-ship notice; one per fulfilling warehouse (supports split shipments)
CREATE TABLE shipments (
                           id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                           sales_order_id  BIGINT NOT NULL REFERENCES sales_orders(id),
                           warehouse_id    BIGINT NOT NULL REFERENCES warehouses(id),
                           status          VARCHAR(20) NOT NULL DEFAULT 'READY_TO_SHIP'
                               CHECK (status IN ('READY_TO_SHIP','HANDED_OVER','CANCELLED')),
                           carrier_name    VARCHAR(100),
                           tracking_number VARCHAR(100),
                           created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
                           updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_orders_status ON sales_orders (status, origin_warehouse_id);
CREATE INDEX idx_items_order ON sales_order_items (order_id);
CREATE INDEX idx_alloc_item ON order_allocations (order_item_id);
CREATE INDEX idx_alloc_wh_status ON order_allocations (warehouse_id, status);
CREATE INDEX idx_shipments_order ON shipments (sales_order_id);