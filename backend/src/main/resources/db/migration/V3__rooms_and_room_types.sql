-- AJ Apartelle - Increment 3: rooms and room types (FR-001, FR-059, FR-060)

-- Needed by the booking overlap rule in V4 (FR-009): lets a GiST index combine "room_id =" with "dates overlap".
-- btree_gist is a trusted extension (PostgreSQL 13+), so the database owner can create it without superuser.
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- A room type carries the capacity, description and nightly rate shown to guests (FR-001).
-- A rate change applies only to bookings created after it, because each booking stores its own rate (FR-060).
CREATE TABLE room_types (
    id            BIGSERIAL PRIMARY KEY,
    name          VARCHAR(50)   NOT NULL,
    description   TEXT,
    capacity      INT           NOT NULL,
    nightly_rate  NUMERIC(10,2) NOT NULL,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_room_types_capacity CHECK (capacity BETWEEN 1 AND 20),
    CONSTRAINT chk_room_types_rate CHECK (nightly_rate > 0)
);
CREATE UNIQUE INDEX ux_room_types_name_lower ON room_types (LOWER(name));

-- Deactivated rooms are hidden from guests and availability; their bookings are kept (FR-059).
CREATE TABLE rooms (
    id            BIGSERIAL PRIMARY KEY,
    room_number   VARCHAR(10) NOT NULL,
    room_type_id  BIGINT      NOT NULL REFERENCES room_types (id),
    status        VARCHAR(10) NOT NULL DEFAULT 'AVAILABLE',
    active        BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_rooms_room_number UNIQUE (room_number),
    CONSTRAINT chk_rooms_status CHECK (status IN ('AVAILABLE', 'OCCUPIED', 'CLEANING'))
);
CREATE INDEX ix_rooms_room_type_id ON rooms (room_type_id);
