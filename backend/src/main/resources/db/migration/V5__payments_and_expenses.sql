-- AJ Apartelle - Increment 3: payments and expenses (FR-027 to FR-029, FR-031 to FR-033, NFR-08)

-- Payments received at the front desk in cash or by GCash (FR-027). Never deleted; the owner may void one with a
-- reason (FR-029), and a voided payment stays visible but is left out of every total (FR-028).
CREATE TABLE payments (
    id                 BIGSERIAL PRIMARY KEY,
    booking_id         BIGINT        NOT NULL REFERENCES bookings (id),
    client_request_id  VARCHAR(36),                             -- a form submitted twice is saved once (FR-069 later)
    amount             NUMERIC(10,2) NOT NULL,
    method             VARCHAR(5)    NOT NULL,
    gcash_reference    VARCHAR(30),
    received_by        BIGINT        NOT NULL REFERENCES users (id),
    received_at        TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    voided_at          TIMESTAMPTZ,
    voided_by          BIGINT        REFERENCES users (id),
    void_reason        TEXT,
    CONSTRAINT uq_payments_client_request_id UNIQUE (client_request_id),
    CONSTRAINT chk_payments_amount CHECK (amount > 0),
    CONSTRAINT chk_payments_method CHECK (method IN ('CASH', 'GCASH')),
    -- Q8: GCash needs its reference number (1 to 30 letters or digits); cash has none.
    CONSTRAINT chk_payments_gcash_reference CHECK (
        (method = 'GCASH' AND gcash_reference ~ '^[A-Za-z0-9]{1,30}$')
        OR (method = 'CASH' AND gcash_reference IS NULL)),
    CONSTRAINT chk_payments_void CHECK (voided_at IS NULL OR (void_reason IS NOT NULL AND voided_by IS NOT NULL))
);
CREATE INDEX ix_payments_booking ON payments (booking_id);
CREATE INDEX ix_payments_received_at ON payments (received_at);
CREATE TRIGGER trg_payments_no_delete BEFORE DELETE ON payments
    FOR EACH ROW EXECUTE FUNCTION forbid_delete();
CREATE TRIGGER trg_payments_no_truncate BEFORE TRUNCATE ON payments
    FOR EACH STATEMENT EXECUTE FUNCTION forbid_delete();

-- Expense categories (FR-031). Managed by the owner with FR-033 later; deactivated ones stay on old expenses.
CREATE TABLE expense_categories (
    id      BIGSERIAL PRIMARY KEY,
    name    VARCHAR(50) NOT NULL,
    active  BOOLEAN     NOT NULL DEFAULT TRUE
);
CREATE UNIQUE INDEX ux_expense_categories_name_lower ON expense_categories (LOWER(name));
INSERT INTO expense_categories (name) VALUES
    ('Supplies'), ('Repairs and maintenance'), ('Utilities'), ('Laundry'), ('Toiletries'), ('Other');

-- Daily expenses recorded by staff (FR-031, FR-032). Never deleted (NFR-08).
CREATE TABLE expenses (
    id                 BIGSERIAL PRIMARY KEY,
    category_id        BIGINT        NOT NULL REFERENCES expense_categories (id),
    client_request_id  VARCHAR(36),
    amount             NUMERIC(10,2) NOT NULL,
    description        VARCHAR(150)  NOT NULL,
    expense_date       DATE          NOT NULL,
    receipt_photo_url  VARCHAR(500),                            -- FR-034, later
    recorded_by        BIGINT        NOT NULL REFERENCES users (id),
    recorded_at        TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_expenses_client_request_id UNIQUE (client_request_id),
    CONSTRAINT chk_expenses_amount CHECK (amount > 0),
    CONSTRAINT chk_expenses_description CHECK (length(btrim(description)) > 0)
);
CREATE INDEX ix_expenses_expense_date ON expenses (expense_date);
CREATE TRIGGER trg_expenses_no_delete BEFORE DELETE ON expenses
    FOR EACH ROW EXECUTE FUNCTION forbid_delete();
CREATE TRIGGER trg_expenses_no_truncate BEFORE TRUNCATE ON expenses
    FOR EACH STATEMENT EXECUTE FUNCTION forbid_delete();
