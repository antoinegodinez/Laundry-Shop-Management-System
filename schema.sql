CREATE TABLE user_account (
    user_id SERIAL PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password_hash TEXT NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    role VARCHAR(50) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE customer (
    customer_id SERIAL PRIMARY KEY,
    full_name VARCHAR(150) NOT NULL,
    phone_number VARCHAR(50) NOT NULL,
    address_notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE service_type (
    service_id SERIAL PRIMARY KEY,
    service_name VARCHAR(120) NOT NULL,
    pricing_unit VARCHAR(30) NOT NULL,
    unit_rate NUMERIC(10, 2) NOT NULL,
    min_quantity NUMERIC(10, 2) NOT NULL DEFAULT 0,
    turnaround_hours INTEGER NOT NULL DEFAULT 24,
    is_active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE laundry_order (
    order_id SERIAL PRIMARY KEY,
    customer_id INTEGER NOT NULL REFERENCES customer(customer_id),
    created_by_user_id INTEGER NOT NULL REFERENCES user_account(user_id),
    tracking_code VARCHAR(60) NOT NULL UNIQUE,
    status VARCHAR(40) NOT NULL DEFAULT 'Received',
    total_amount NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    amount_paid NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    balance_due NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    special_notes TEXT,
    due_at TIMESTAMP,
    received_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    claimed_at TIMESTAMP
);

CREATE TABLE order_item (
    order_item_id SERIAL PRIMARY KEY,
    order_id INTEGER NOT NULL REFERENCES laundry_order(order_id) ON DELETE CASCADE,
    service_id INTEGER NOT NULL REFERENCES service_type(service_id),
    quantity NUMERIC(10, 2) NOT NULL,
    applied_rate NUMERIC(10, 2) NOT NULL,
    subtotal NUMERIC(10, 2) NOT NULL
);

CREATE TABLE payment (
    payment_id SERIAL PRIMARY KEY,
    order_id INTEGER NOT NULL REFERENCES laundry_order(order_id) ON DELETE CASCADE,
    received_by_user_id INTEGER NOT NULL REFERENCES user_account(user_id),
    amount NUMERIC(10, 2) NOT NULL,
    method VARCHAR(50) NOT NULL,
    paid_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE consumable_item (
    item_id SERIAL PRIMARY KEY,
    item_name VARCHAR(120) NOT NULL,
    unit VARCHAR(40) NOT NULL,
    stock_qty NUMERIC(10, 2) NOT NULL DEFAULT 0,
    reorder_level NUMERIC(10, 2) NOT NULL DEFAULT 0,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
