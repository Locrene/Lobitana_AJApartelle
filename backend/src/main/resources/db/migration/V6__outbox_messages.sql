-- AJ Apartelle - Hardening: Google Calendar outbox (FR-047 to FR-051, NFR-12, SRS Section 2.1 and ERD OUTBOX_MESSAGES)
--
-- A row is written in the same transaction as the booking change it describes, so a booking is never saved without
-- its calendar update and never rolled back because of Google. A background worker sends the rows after commit and
-- retries a failed row every 5 minutes for up to 24 hours (counted from its first attempt), then marks it FAILED.
-- Holds Google Calendar updates only (SMS was removed in SRS v1.5). The payload holds only what the event shows:
-- room, guest first name and last initial, dates and booking reference (FR-050, NFR-21).
CREATE TABLE outbox_messages (
    id                  BIGSERIAL PRIMARY KEY,
    booking_id          BIGINT       NOT NULL REFERENCES bookings (id),
    type                VARCHAR(20)  NOT NULL,
    payload             JSONB        NOT NULL,
    status              VARCHAR(10)  NOT NULL DEFAULT 'PENDING',
    attempts            INT          NOT NULL DEFAULT 0,
    next_attempt_at     TIMESTAMPTZ  NOT NULL,
    last_error          TEXT,                                    -- error class or HTTP status only, never personal data
    created_at          TIMESTAMPTZ  NOT NULL,
    first_attempted_at  TIMESTAMPTZ,                             -- start of the 24-hour retry window
    sent_at             TIMESTAMPTZ,
    CONSTRAINT chk_outbox_type CHECK (type IN ('CALENDAR_CREATE', 'CALENDAR_UPDATE', 'CALENDAR_DELETE')),
    CONSTRAINT chk_outbox_status CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    CONSTRAINT chk_outbox_attempts CHECK (attempts >= 0),
    CONSTRAINT chk_outbox_sent CHECK (status <> 'SENT' OR sent_at IS NOT NULL)
);

-- The worker picks due rows in order; the booking page reads a booking's latest row.
CREATE INDEX ix_outbox_due ON outbox_messages (next_attempt_at, id) WHERE status = 'PENDING';
CREATE INDEX ix_outbox_booking ON outbox_messages (booking_id, id);
CREATE INDEX ix_outbox_status ON outbox_messages (status, id);
