CREATE TABLE users (
                       id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                       name          VARCHAR(100) NOT NULL,
                       email         VARCHAR(150) NOT NULL UNIQUE,
                       password_hash VARCHAR(255) NOT NULL,
                       role          VARCHAR(30)  NOT NULL
                           CHECK (role IN ('OWNER','WAREHOUSE_MANAGER','SALES_MANAGER','WORKER')),
                       phone         VARCHAR(20),
                       is_active     BOOLEAN NOT NULL DEFAULT TRUE,
                       created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
                       updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE warehouses (
                            id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                            code       VARCHAR(20)  NOT NULL UNIQUE,
                            name       VARCHAR(100) NOT NULL,
                            address    VARCHAR(255),
                            city       VARCHAR(80)  NOT NULL,
                            state      VARCHAR(80),
                            latitude   NUMERIC(9,6),   -- optional, reserved for Phase 2
                            longitude  NUMERIC(9,6),   -- optional, reserved for Phase 2
                            is_active  BOOLEAN NOT NULL DEFAULT TRUE,
                            created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                            updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE user_warehouses (
                                 user_id      BIGINT NOT NULL REFERENCES users(id),
                                 warehouse_id BIGINT NOT NULL REFERENCES warehouses(id),
                                 PRIMARY KEY (user_id, warehouse_id)
);

CREATE TABLE storage_locations (
                                   id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                   warehouse_id BIGINT NOT NULL REFERENCES warehouses(id),
                                   code         VARCHAR(30) NOT NULL,
                                   type         VARCHAR(20) NOT NULL DEFAULT 'STORAGE'
                                       CHECK (type IN ('RECEIVING','STORAGE','IN_TRANSIT')),
                                   zone         VARCHAR(20),
                                   row_no       VARCHAR(20),
                                   shelf        VARCHAR(20),
                                   bin          VARCHAR(20),
                                   is_active    BOOLEAN NOT NULL DEFAULT TRUE,
                                   UNIQUE (warehouse_id, code)
);

CREATE TABLE products (
                          id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                          sku        VARCHAR(50)  NOT NULL UNIQUE,
                          name       VARCHAR(150) NOT NULL,
                          category   VARCHAR(80),
                          uom        VARCHAR(20) NOT NULL DEFAULT 'PCS',
                          unit_price NUMERIC(12,2),
                          cost_price NUMERIC(12,2),
                          is_active  BOOLEAN NOT NULL DEFAULT TRUE,
                          created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                          updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE reorder_levels (
                                product_id   BIGINT NOT NULL REFERENCES products(id),
                                warehouse_id BIGINT NOT NULL REFERENCES warehouses(id),
                                level        INT NOT NULL CHECK (level >= 0),
                                PRIMARY KEY (product_id, warehouse_id)
);

CREATE TABLE suppliers (
                           id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                           company_name   VARCHAR(150) NOT NULL,
                           contact_person VARCHAR(100),
                           mobile_no      VARCHAR(20),
                           email          VARCHAR(150),
                           address        VARCHAR(255),
                           city           VARCHAR(80),
                           is_active      BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE supplier_products (
                                   supplier_id    BIGINT NOT NULL REFERENCES suppliers(id),
                                   product_id     BIGINT NOT NULL REFERENCES products(id),
                                   supplier_price NUMERIC(12,2),
                                   PRIMARY KEY (supplier_id, product_id)
);

CREATE TABLE customers (
                           id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                           name             VARCHAR(100) NOT NULL,
                           email            VARCHAR(150),
                           phone            VARCHAR(20),
                           shipping_address VARCHAR(255),
                           city             VARCHAR(80),
                           source           VARCHAR(50)
);

CREATE TABLE audit_logs (
                            id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                            user_id    BIGINT REFERENCES users(id),
                            action     VARCHAR(50) NOT NULL,
                            entity     VARCHAR(50) NOT NULL,
                            entity_id  BIGINT,
                            details    TEXT,
                            created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);