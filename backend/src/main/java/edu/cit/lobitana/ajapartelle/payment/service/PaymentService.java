package edu.cit.lobitana.ajapartelle.payment.service;

import edu.cit.lobitana.ajapartelle.audit.service.AuditService;
import edu.cit.lobitana.ajapartelle.booking.entity.Booking;
import edu.cit.lobitana.ajapartelle.booking.entity.BookingStatus;
import edu.cit.lobitana.ajapartelle.booking.repository.BookingRepository;
import edu.cit.lobitana.ajapartelle.common.error.ApiException;
import edu.cit.lobitana.ajapartelle.payment.dto.PaymentResponse;
import edu.cit.lobitana.ajapartelle.payment.dto.RecordPaymentRequest;
import edu.cit.lobitana.ajapartelle.payment.entity.Payment;
import edu.cit.lobitana.ajapartelle.payment.entity.PaymentMethod;
import edu.cit.lobitana.ajapartelle.payment.repository.PaymentRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Payment recording (FR-027) and the paid flag (FR-028). Each payment locks its booking first, so payments of one
 * booking, and a form sent twice, are handled one at a time: the paid flag is always right and a repeated
 * clientRequestId returns the payment already saved. Every create is audited, and so is the booking when its
 * paid flag changes (NFR-08).
 */
@Service
public class PaymentService {
    /** Q13: payments are taken for confirmed, checked-in and checked-out bookings; refunds are out of scope (FR-064). */
    static final Set<BookingStatus> PAYABLE = EnumSet.of(BookingStatus.CONFIRMED, BookingStatus.CHECKED_IN,
            BookingStatus.CHECKED_OUT);
    private static final String GCASH_REFERENCE = "^[A-Za-z0-9]{1,30}$";

    private final PaymentRepository payments;
    private final BookingRepository bookings;
    private final AuditService audit;
    private final Clock clock;
    private final ZoneId zone;

    public PaymentService(PaymentRepository payments, BookingRepository bookings, AuditService audit,
                          Clock clock, ZoneId businessZone) {
        this.payments = payments;
        this.bookings = bookings;
        this.audit = audit;
        this.clock = clock;
        this.zone = businessZone;
    }

    /** A saved payment, and whether this call created it (false: the same clientRequestId was sent before). */
    public record Recorded(Payment payment, boolean created) {}

    @Transactional
    public Recorded record(Long bookingId, Long staffId, RecordPaymentRequest req) {
        validateReference(req);
        Booking booking = bookings.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "BOOKING_NOT_FOUND", "Booking not found."));

        if (req.clientRequestId() != null) {
            var earlier = payments.findByClientRequestId(req.clientRequestId());
            if (earlier.isPresent()) {
                if (!earlier.get().getBookingId().equals(bookingId)) {
                    throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_REQUEST",
                            "This form was already used for another booking. Please reload the page and try again.");
                }
                return new Recorded(earlier.get(), false);
            }
        }
        if (!PAYABLE.contains(booking.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS",
                    "Payments can be recorded only for confirmed, checked-in or checked-out bookings. Booking "
                            + booking.getReference() + " is " + booking.getStatus() + ".");
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        Payment p = payments.saveAndFlush(new Payment(bookingId, req.clientRequestId(), req.amount(), req.method(),
                req.method() == PaymentMethod.GCASH ? req.gcashReference() : null, staffId, now));
        audit.record(AuditService.PAYMENT, p.getId(), "CREATE", staffId, null, p.auditSnapshot());
        updatePaidFlag(booking, staffId, now);
        return new Recorded(p, true);
    }

    /**
     * FR-029: only the owner voids a payment, with a reason. The payment is never deleted: it stays listed with its
     * void details and is left out of every total; the booking's paid flag is recalculated. Locks the booking first,
     * then the payment (the same order as recording a payment), so a void and a new payment cannot interleave.
     */
    @Transactional
    public Payment voidPayment(Long paymentId, Long ownerId, String reason) {
        Long bookingId = payments.findBookingIdById(paymentId).orElseThrow(PaymentService::paymentNotFound);
        Booking booking = bookings.findByIdForUpdate(bookingId).orElseThrow(PaymentService::paymentNotFound);
        Payment p = payments.findByIdForUpdate(paymentId).orElseThrow(PaymentService::paymentNotFound);
        if (p.isVoided()) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_VOIDED",
                    "This payment was already voided on " + p.getVoidedAt().atZoneSameInstant(zone).toLocalDate()
                            + ". Reason: " + p.getVoidReason());
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        Map<String, Object> before = p.auditSnapshot();
        p.markVoided(ownerId, reason, now);
        payments.saveAndFlush(p);
        audit.record(AuditService.PAYMENT, p.getId(), "VOID", ownerId, before, p.auditSnapshot());
        updatePaidFlag(booking, ownerId, now);
        return p;
    }

    /** FR-028: paid when total − valid payments ≤ 0; a change of the flag is a booking update and is audited. */
    private void updatePaidFlag(Booking booking, Long userId, OffsetDateTime now) {
        boolean nowPaid = booking.getTotalAmount().subtract(payments.sumValid(booking.getId())).signum() <= 0;
        if (nowPaid != booking.isPaid()) {
            Map<String, Object> before = booking.auditSnapshot();
            booking.markPaid(nowPaid, now);
            bookings.saveAndFlush(booking);
            audit.record(AuditService.BOOKING, booking.getId(), "PAID", userId, before, booking.auditSnapshot());
        }
    }

    private static ApiException paymentNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment not found.");
    }

    /** Payments of one booking, oldest first, voided ones included (FR-029 keeps them visible). */
    @Transactional(readOnly = true)
    public List<PaymentResponse> list(Long bookingId) {
        if (!bookings.existsById(bookingId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "BOOKING_NOT_FOUND", "Booking not found.");
        }
        return payments.findWithReceiverName(bookingId).stream()
                .map(row -> PaymentResponse.from((Payment) row[0], (String) row[1])).toList();
    }

    @Transactional(readOnly = true)
    public PaymentResponse view(Payment p) {
        return payments.findWithReceiverName(p.getBookingId()).stream()
                .filter(row -> ((Payment) row[0]).getId().equals(p.getId()))
                .map(row -> PaymentResponse.from((Payment) row[0], (String) row[1]))
                .findFirst().orElseGet(() -> PaymentResponse.from(p, null));
    }

    /** Today's income: valid payments received today, Asia/Manila (FR-035). */
    @Transactional(readOnly = true)
    public BigDecimal incomeOn(LocalDate day) {
        return payments.sumValidReceivedBetween(day.atStartOfDay(zone).toOffsetDateTime(),
                day.plusDays(1).atStartOfDay(zone).toOffsetDateTime());
    }

    /** Q8: GCash needs its reference number (1 to 30 letters or digits); cash must not have one. */
    private static void validateReference(RecordPaymentRequest req) {
        if (req.method() == PaymentMethod.GCASH) {
            if (req.gcashReference() == null) {
                throw ApiException.invalidField("gcashReference", "Enter the GCash reference number.");
            }
            if (!req.gcashReference().matches(GCASH_REFERENCE)) {
                throw ApiException.invalidField("gcashReference", "The GCash reference number must be 1 to 30 letters or digits.");
            }
        } else if (req.gcashReference() != null) {
            throw ApiException.invalidField("gcashReference", "A cash payment has no GCash reference number.");
        }
    }
}
