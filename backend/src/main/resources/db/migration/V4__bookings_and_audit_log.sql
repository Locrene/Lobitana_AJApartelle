-- AJ Apartelle - Increment 3: bookings, booking references and the audit log
-- (FR-006 to FR-012, FR-014 to FR-019, FR-021 to FR-024, NFR-08, NFR-13)

CREATE TABLE bookings (
    id                 BIGSERIAL PRIMARY KEY,
    reference          VARCHAR(12)   NOT NULL,                  -- AJ-YYMM-NNNN (FR-008)
    room_id            BIGINT        NOT NULL REFERENCES rooms (id),
    guest_user_id      BIGINT        REFERENCES users (id),     -- NULL for walk-in and phone guests
    guest_name         VARCHAR(100)  NOT NULL,
    guest_mobile       VARCHAR(11)   NOT NULL,
    check_in_date      DATE          NOT NULL,
    check_out_date     DATE          NOT NULL,
    source             VARCHAR(10)   NOT NULL,
    status             VARCHAR(12)   NOT NULL,
    nightly_rate       NUMERIC(10,2) NOT NULL,                  -- rate when the booking was made (FR-060)
    total_amount       NUMERIC(10,2) NOT NULL,
    paid               BOOLEAN       NOT NULL DEFAULT FALSE,    -- FR-028
    expires_at         TIMESTAMPTZ,                             -- PENDING only (FR-008, FR-010)
    calendar_event_id  VARCHAR(255),                            -- FR-047, later increment
    created_by         BIGINT        NOT NULL REFERENCES users (id),
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    confirmed_by       BIGINT        REFERENCES users (id),     -- FR-015
    confirmed_at       TIMESTAMPTZ,
    status_reason      VARCHAR(250),                            -- decline or cancel reason (FR-016, FR-019)
    cancelled_by       BIGINT        REFERENCES users (id),
    cancelled_at       TIMESTAMPTZ,
    checked_in_at      TIMESTAMPTZ,                             -- FR-022
    checked_out_at     TIMESTAMPTZ,                             -- FR-023
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_bookings_reference UNIQUE (reference),
    CONSTRAINT chk_bookings_reference CHECK (reference ~ '^AJ-[0-9]{4}-[0-9]{4}$'),
    CONSTRAINT chk_bookings_mobile CHECK (guest_mobile ~ '^09[0-9]{9}$'),
    CONSTRAINT chk_bookings_dates CHECK (check_out_date > check_in_date),
    CONSTRAINT chk_bookings_source CHECK (source IN ('ONLINE', 'WALK_IN', 'PHONE')),
    CONSTRAINT chk_bookings_status CHECK (status IN
        ('PENDING', 'CONFIRMED', 'DECLINED', 'EXPIRED', 'CANCELLED', 'CHECKED_IN', 'CHECKED_OUT')),
    CONSTRAINT chk_bookings_amounts CHECK (nightly_rate > 0 AND total_amount >= 0),
    CONSTRAINT chk_bookings_pending_expiry CHECK (status <> 'PENDING' OR expires_at IS NOT NULL),
    CONSTRAINT chk_bookings_online_guest CHECK (source <> 'ONLINE' OR guest_user_id IS NOT NULL),
    -- FR-009, NFR-13: no two PENDING, CONFIRMED or CHECKED_IN bookings of one room may share a night.
    -- Half-open ranges [check-in, check-out), so a guest may arrive on the day the previous one leaves.
    CONSTRAINT ex_bookings_room_dates EXCLUDE USING gist (
        room_id WITH =,
        daterange(check_in_date, check_out_date, '[)') WITH &&
    ) WHERE (status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN'))
);
CREATE INDEX ix_bookings_status_check_in ON bookings (status, check_in_date);
CREATE INDEX ix_bookings_status_check_out ON bookings (status, check_out_date);
CREATE INDEX ix_bookings_guest_created ON bookings (guest_user_id, created_at DESC);
CREATE INDEX ix_bookings_pending_expiry ON bookings (expires_at) WHERE status = 'PENDING';

-- The NNNN part of AJ-YYMM-NNNN restarts every month (YYMM = month of creation, Asia/Manila).
-- Incremented in the booking's own transaction, so a rejected booking does not use up a number.
CREATE TABLE booking_reference_counters (
    year_month   CHAR(4) PRIMARY KEY,
    last_number  INT     NOT NULL
);

-- Every create and update of bookings, payments and expenses (NFR-08, FR-038).
-- changed_by is NULL for changes made by the system itself, such as expiring requests (FR-010).
CREATE TABLE audit_log (
    id          BIGSERIAL PRIMARY KEY,
    entity      VARCHAR(20) NOT NULL,
    entity_id   BIGINT      NOT NULL,
    action      VARCHAR(20) NOT NULL,
    changed_by  BIGINT      REFERENCES users (id),
    changed_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    old_value   JSONB,
    new_value   JSONB
);
CREATE INDEX ix_audit_log_changed_at ON audit_log (changed_at);
CREATE INDEX ix_audit_log_entity ON audit_log (entity, entity_id);
CREATE INDEX ix_audit_log_changed_by ON audit_log (changed_by);

-- Records that must never be hard-deleted (NFR-08). Reused by payments and expenses in V5.
CREATE FUNCTION forbid_delete() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Rows of % are never deleted (NFR-08)', TG_TABLE_NAME USING ERRCODE = 'restrict_violation';
END;
$$;
CREATE TRIGGER trg_audit_log_no_delete BEFORE DELETE ON audit_log
    FOR EACH ROW EXECUTE FUNCTION forbid_delete();
CREATE TRIGGER trg_audit_log_no_truncate BEFORE TRUNCATE ON audit_log
    FOR EACH STATEMENT EXECUTE FUNCTION forbid_delete();
