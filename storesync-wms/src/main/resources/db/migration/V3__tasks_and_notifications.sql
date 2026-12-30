CREATE TABLE tasks (
                       id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                       task_type          VARCHAR(20) NOT NULL
                           CHECK (task_type IN ('PUTAWAY','PICK','TRANSFER_PICK')),
                       status             VARCHAR(20) NOT NULL DEFAULT 'ASSIGNED'
                           CHECK (status IN ('ASSIGNED','IN_PROGRESS','COMPLETED','SHORT','CANCELLED')),
                       warehouse_id       BIGINT NOT NULL REFERENCES warehouses(id),
                       product_id         BIGINT NOT NULL REFERENCES products(id),
                       quantity           INT NOT NULL CHECK (quantity > 0),
                       completed_qty      INT NOT NULL DEFAULT 0 CHECK (completed_qty >= 0),
                       from_location_id   BIGINT REFERENCES storage_locations(id),
                       to_location_id     BIGINT REFERENCES storage_locations(id),
                       assigned_worker_id BIGINT REFERENCES users(id),
                       assigned_by        BIGINT REFERENCES users(id),
    -- logical link: GRN_LINE | ORDER_ALLOCATION | TRANSFER_ITEM (not a real FK)
                       reference_type     VARCHAR(30),
                       reference_id       BIGINT,
    -- Phase 2 columns, no logic in Phase 1
                       priority           VARCHAR(10) NOT NULL DEFAULT 'NORMAL'
                           CHECK (priority IN ('HIGH','NORMAL','LOW')),
                       due_at             TIMESTAMPTZ,
                       sequence_no        INT,
                       parent_task_id     BIGINT REFERENCES tasks(id),
                       notes              VARCHAR(255),
                       created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
                       updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
                       completed_at       TIMESTAMPTZ
);

CREATE INDEX idx_tasks_worker_status ON tasks (assigned_worker_id, status);
CREATE INDEX idx_tasks_warehouse_status ON tasks (warehouse_id, status);
CREATE INDEX idx_tasks_reference ON tasks (reference_type, reference_id);

CREATE TABLE notifications (
                               id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                               user_id        BIGINT NOT NULL REFERENCES users(id),
                               type           VARCHAR(30) NOT NULL,
                               message        VARCHAR(255) NOT NULL,
                               reference_type VARCHAR(30),
                               reference_id   BIGINT,
                               is_read        BOOLEAN NOT NULL DEFAULT FALSE,
                               created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_notifications_user_unread ON notifications (user_id, is_read, created_at);