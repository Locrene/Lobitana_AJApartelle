package edu.cit.lobitana.ajapartelle.support;

import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Inserts bookings straight into the database for states the API cannot create on demand
 * (a stay that started yesterday, an overdue departure, an expired request).
 */
public class TestBookings {
    private static final AtomicInteger NEXT = new AtomicInteger();
    private final JdbcTemplate jdbc;
    private final String monthPrefix;

    /** monthPrefix keeps references apart per test class, e.g. "AJ-9902-"; never a month the API generates. */
    public TestBookings(JdbcTemplate jdbc, String monthPrefix) {
        this.jdbc = jdbc;
        this.monthPrefix = monthPrefix;
    }

    /** A walk-in style booking (no guest account) created by the given user. */
    public long insert(long roomId, long createdBy, String status, LocalDate in, LocalDate out) {
        return insert(roomId, null, createdBy, status, in, out, null);
    }

    public long insert(long roomId, Long guestUserId, long createdBy, String status, LocalDate in, LocalDate out,
                       OffsetDateTime expiresAt) {
        String ref = monthPrefix + "%04d".formatted(NEXT.incrementAndGet());
        String source = guestUserId == null ? "WALK_IN" : "ONLINE";
        OffsetDateTime expiry = expiresAt != null || !"PENDING".equals(status) ? expiresAt : OffsetDateTime.now().plusHours(1);
        return jdbc.queryForObject("""
                INSERT INTO bookings (reference, room_id, guest_user_id, guest_name, guest_mobile, check_in_date,
                    check_out_date, source, status, nightly_rate, total_amount, expires_at, created_by)
                VALUES (?, ?, ?, 'Juan Dela Cruz', '09181234567', ?, ?, ?, ?, 1000, 1000 * (?::date - ?::date), ?, ?)
                RETURNING id""", Long.class, ref, roomId, guestUserId, in, out, source, status, out, in, expiry, createdBy);
    }

    public String status(long bookingId) {
        return jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId);
    }

    public String roomStatus(long roomId) {
        return jdbc.queryForObject("SELECT status FROM rooms WHERE id = ?", String.class, roomId);
    }
}
