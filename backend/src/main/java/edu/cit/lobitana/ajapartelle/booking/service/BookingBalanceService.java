package edu.cit.lobitana.ajapartelle.booking.service;

import edu.cit.lobitana.ajapartelle.booking.entity.Booking;
import edu.cit.lobitana.ajapartelle.payment.repository.PaymentRepository;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Amount paid and balance of a booking (FR-028): balance = total amount − all valid (not voided) payments.
 * The single place that sums payments; the check-out warning (FR-024), the guest list (FR-011) and the staff
 * screens all read it here.
 */
@Service
public class BookingBalanceService {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final PaymentRepository payments;

    public BookingBalanceService(PaymentRepository payments) {
        this.payments = payments;
    }

    public BigDecimal amountPaid(Booking booking) {
        return scale(payments.sumValid(booking.getId()));
    }

    public BigDecimal balance(Booking booking) {
        return booking.getTotalAmount().subtract(amountPaid(booking));
    }

    /** Amount paid for each booking of a list, in one query; bookings without payments map to 0.00. */
    public Map<Long, BigDecimal> amountsPaid(Collection<Booking> bookings) {
        Map<Long, BigDecimal> paid = new HashMap<>();
        if (bookings.isEmpty()) return paid;
        List<Long> ids = bookings.stream().map(Booking::getId).toList();
        for (Object[] row : payments.sumValidByBooking(ids)) paid.put((Long) row[0], scale((BigDecimal) row[1]));
        for (Long id : ids) paid.putIfAbsent(id, ZERO);
        return paid;
    }

    private static BigDecimal scale(BigDecimal amount) {
        return amount == null ? ZERO : amount.setScale(2, RoundingMode.HALF_UP);
    }
}
