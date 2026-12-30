CREATE TABLE purchase_orders (
                                 id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                 po_number     VARCHAR(30) NOT NULL UNIQUE,
                                 supplier_id   BIGINT NOT NULL REFERENCES suppliers(id),
                                 warehouse_id  BIGINT NOT NULL REFERENCES warehouses(id),
                                 status        VARCHAR(25) NOT NULL DEFAULT 'DRAFT'
                                     CHECK (status IN ('DRAFT','SENT','PARTIALLY_RECEIVED','RECEIVED','CLOSED','CANCELLED')),
                                 expected_date DATE,
                                 created_by    BIGINT REFERENCES users(id),
                                 created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
                                 updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE po_items (
                          id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                          po_id        BIGINT NOT NULL REFERENCES purchase_orders(id),
                          product_id   BIGINT NOT NULL REFERENCES products(id),
                          ordered_qty  INT NOT NULL CHECK (ordered_qty > 0),
                          received_qty INT NOT NULL DEFAULT 0 CHECK (received_qty >= 0),
                          unit_cost    NUMERIC(12,2),
                          UNIQUE (po_id, product_id)
);

CREATE TABLE grn (
                     id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                     grn_number   VARCHAR(30) NOT NULL UNIQUE,
                     po_id        BIGINT NOT NULL REFERENCES purchase_orders(id),
                     warehouse_id BIGINT NOT NULL REFERENCES warehouses(id),
                     status       VARCHAR(15) NOT NULL DEFAULT 'DRAFT'
                         CHECK (status IN ('DRAFT','CONFIRMED','CANCELLED')),
                     received_by  BIGINT REFERENCES users(id),
                     received_at  TIMESTAMPTZ,
                     remarks      VARCHAR(255),
                     created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE grn_lines (
                           id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                           grn_id       BIGINT NOT NULL REFERENCES grn(id),
                           po_item_id   BIGINT NOT NULL REFERENCES po_items(id),
                           product_id   BIGINT NOT NULL REFERENCES products(id),
                           received_qty INT NOT NULL CHECK (received_qty >= 0),
                           accepted_qty INT NOT NULL CHECK (accepted_qty >= 0),
                           damaged_qty  INT NOT NULL DEFAULT 0 CHECK (damaged_qty >= 0),
                           CONSTRAINT chk_grn_line_qty CHECK (received_qty = accepted_qty + damaged_qty)
);

-- Detail of damage; GRN_LINE.damaged_qty stays the single source of truth for quantity
CREATE TABLE damage_reports (
                                id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                grn_line_id BIGINT NOT NULL REFERENCES grn_lines(id),
                                quantity    INT NOT NULL CHECK (quantity > 0),
                                reason      VARCHAR(50),
                                description VARCHAR(255),
                                photo_url   VARCHAR(255),
                                reported_by BIGINT REFERENCES users(id),
                                created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_po_warehouse_status ON purchase_orders (warehouse_id, status);
CREATE INDEX idx_grn_po ON grn (po_id);