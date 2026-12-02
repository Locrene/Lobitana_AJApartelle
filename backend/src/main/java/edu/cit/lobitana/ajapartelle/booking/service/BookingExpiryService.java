package edu.cit.lobitana.ajapartelle.booking.service;

import edu.cit.lobitana.ajapartelle.audit.service.AuditService;
import edu.cit.lobitana.ajapartelle.booking.entity.Booking;
import edu.cit.lobitana.ajapartelle.booking.repository.BookingRepository;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * FR-010: PENDING requests whose expiry time has passed become EXPIRED, which releases the room (FR-002, FR-009).
 * The change is audited with changed_by NULL, because the system made it (NFR-08). The decline SMS (FR-053)
 * is added with the SMS feature.
 */
@Service
public class BookingExpiryService {
    static final int BATCH = 200;

    private final BookingRepository bookings;
    private final AuditService audit;

    public BookingExpiryService(BookingRepository bookings, AuditService audit) {
        this.bookings = bookings;
        this.audit = audit;
    }

    /** Expires one batch; returns how many were expired. Rows that staff are changing right now are skipped. */
    @Transactional
    public int expireBatch(OffsetDateTime now) {
        List<Booking> due = bookings.findExpirable(now, PageRequest.of(0, BATCH));
        for (Booking b : due) {
            Map<String, Object> before = b.auditSnapshot();
            b.expire(now);
            audit.record(AuditService.BOOKING, b.getId(), "EXPIRE", null, before, b.auditSnapshot());
        }
        bookings.flush();
        return due.size();
    }
}
