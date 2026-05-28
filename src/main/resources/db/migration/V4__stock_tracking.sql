ALTER TABLE menu_items
    ADD COLUMN track_stock          BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN stock_quantity       INT     NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0),
    ADD COLUMN low_stock_threshold  INT     NOT NULL DEFAULT 0 CHECK (low_stock_threshold >= 0);

CREATE TABLE stock_movements (
    id             BIGSERIAL PRIMARY KEY,
    menu_item_id   BIGINT       NOT NULL REFERENCES menu_items(id),
    delta          INT          NOT NULL,
    reason         VARCHAR(32)  NOT NULL CHECK (reason IN ('SALE','RESTOCK','ADJUSTMENT','REFUND','WASTE')),
    order_id       BIGINT,
    actor_user_id  BIGINT       REFERENCES users(id),
    note           VARCHAR(255),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_stock_movements_item    ON stock_movements(menu_item_id);
CREATE INDEX idx_stock_movements_order   ON stock_movements(order_id);
CREATE INDEX idx_stock_movements_created ON stock_movements(created_at);
