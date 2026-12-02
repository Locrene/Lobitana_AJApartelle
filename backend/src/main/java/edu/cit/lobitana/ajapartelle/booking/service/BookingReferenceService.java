package edu.cit.lobitana.ajapartelle.booking.service;

import edu.cit.lobitana.ajapartelle.common.error.ApiException;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;

/**
 * Next booking reference AJ-YYMM-NNNN (FR-008). The monthly counter row is incremented in the booking's own
 * transaction: if the booking is refused (e.g. 409 overlap), the number is given back, so references have no gaps.
 */
@Service
public class BookingReferenceService {
    private final JdbcTemplate jdbc;

    public BookingReferenceService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String next(YearMonth month) {
        String key = "%02d%02d".formatted(month.getYear() % 100, month.getMonthValue());
        Integer number = jdbc.queryForObject("""
                INSERT INTO booking_reference_counters (year_month, last_number) VALUES (?, 1)
                ON CONFLICT (year_month) DO UPDATE SET last_number = booking_reference_counters.last_number + 1
                RETURNING last_number""", Integer.class, key);
        if (number == null || number > 9999) {
            throw new ApiException(HttpStatus.CONFLICT, "BOOKING_LIMIT_REACHED",
                    "No more booking references are available this month. Please contact the front desk.");
        }
        return BookingRules.reference(month, number);
    }
}
