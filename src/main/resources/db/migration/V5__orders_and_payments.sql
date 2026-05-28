CREATE SEQUENCE order_number_seq START WITH 1000 INCREMENT BY 1;

CREATE TABLE orders (
    id             BIGSERIAL PRIMARY KEY,
    order_number   BIGINT         NOT NULL UNIQUE DEFAULT nextval('order_number_seq'),
    customer_id    BIGINT         NOT NULL REFERENCES users(id),
    status         VARCHAR(16)    NOT NULL CHECK (status IN ('PLACED','ACCEPTED','PREPARING','READY','SERVED','CANCELLED')),
    subtotal       NUMERIC(10,2)  NOT NULL CHECK (subtotal >= 0),
    tax            NUMERIC(10,2)  NOT NULL CHECK (tax >= 0),
    total          NUMERIC(10,2)  NOT NULL CHECK (total >= 0),
    placed_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    accepted_at    TIMESTAMPTZ,
    ready_at       TIMESTAMPTZ,
    served_at      TIMESTAMPTZ,
    cancelled_at   TIMESTAMPTZ,
    cancel_reason  VARCHAR(255)
);

CREATE INDEX idx_orders_customer ON orders(customer_id);
CREATE INDEX idx_orders_status   ON orders(status);
CREATE INDEX idx_orders_placed   ON orders(placed_at);

ALTER TABLE stock_movements
    ADD CONSTRAINT fk_stock_movements_order FOREIGN KEY (order_id) REFERENCES orders(id);

CREATE TABLE order_items (
    id                   BIGSERIAL PRIMARY KEY,
    order_id             BIGINT         NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    menu_item_id         BIGINT         NOT NULL REFERENCES menu_items(id),
    item_name_snapshot   VARCHAR(120)   NOT NULL,
    unit_price_snapshot  NUMERIC(10,2)  NOT NULL CHECK (unit_price_snapshot >= 0),
    quantity             INT            NOT NULL CHECK (quantity > 0),
    line_total           NUMERIC(10,2)  NOT NULL CHECK (line_total >= 0)
);

CREATE INDEX idx_order_items_order ON order_items(order_id);
CREATE INDEX idx_order_items_item  ON order_items(menu_item_id);

CREATE TABLE payments (
    id            BIGSERIAL PRIMARY KEY,
    order_id      BIGINT         NOT NULL UNIQUE REFERENCES orders(id),
    amount        NUMERIC(10,2)  NOT NULL CHECK (amount >= 0),
    method        VARCHAR(16)    NOT NULL CHECK (method IN ('CASH','CARD','WALLET')),
    status        VARCHAR(16)    NOT NULL CHECK (status IN ('PENDING','SUCCESS','FAILED','REFUNDED')),
    provider_ref  VARCHAR(120),
    paid_at       TIMESTAMPTZ,
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT now()
);

CREATE INDEX idx_payments_status ON payments(status);
