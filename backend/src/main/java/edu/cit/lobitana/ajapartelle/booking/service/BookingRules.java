package edu.cit.lobitana.ajapartelle.booking.service;

import edu.cit.lobitana.ajapartelle.common.error.ApiException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/** Pure booking rules, kept free of Spring so they can be unit tested with any "today". */
public final class BookingRules {
    /** Longest stay that can be booked (Increment 3 decision Q12). */
    public static final int MAX_NIGHTS = 90;
    /** Furthest check-in date from today (Q12). */
    public static final int MAX_DAYS_AHEAD = 365;

    static final String INVALID_DATES = "INVALID_DATES";

    private BookingRules() {}

    /**
     * FR-003: check-out must be later than check-in, and check-in may not be before today (Asia/Manila).
     * Q1: an online request (FR-006) must start tomorrow or later, because a request for today would already
     * be past its expiry, the start of the check-in date (FR-008). Q12: at most 90 nights, at most 365 days ahead.
     */
    public static void validateStay(LocalDate checkIn, LocalDate checkOut, LocalDate today, boolean onlineRequest) {
        if (checkIn == null) throw ApiException.invalidField(INVALID_DATES, "checkIn", "Choose a check-in date.");
        if (checkOut == null) throw ApiException.invalidField(INVALID_DATES, "checkOut", "Choose a check-out date.");
        if (checkIn.isBefore(today)) {
            throw ApiException.invalidField(INVALID_DATES, "checkIn", "Check-in date cannot be in the past.");
        }
        if (!checkOut.isAfter(checkIn)) {
            throw ApiException.invalidField(INVALID_DATES, "checkOut", "Check-out date must be later than the check-in date.");
        }
        if (onlineRequest && checkIn.equals(today)) {
            throw ApiException.invalidField(INVALID_DATES, "checkIn",
                    "Same-day stays can't be requested online. Please call the front desk or walk in.");
        }
        if (checkIn.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw ApiException.invalidField(INVALID_DATES, "checkIn", "Check-in date can be at most one year ahead.");
        }
        if (nights(checkIn, checkOut) > MAX_NIGHTS) {
            throw ApiException.invalidField(INVALID_DATES, "checkOut", "A stay can be at most " + MAX_NIGHTS + " nights.");
        }
    }

    /**
     * FR-018 (Increment 3 decision): when the check-in date is not being changed it may stay in the past, e.g. a late
     * arrival extending the stay; then only the check-out rules apply. A new check-in date follows all of FR-003.
     */
    public static void validateChange(LocalDate currentCheckIn, LocalDate checkIn, LocalDate checkOut, LocalDate today) {
        if (checkIn != null && checkIn.equals(currentCheckIn)) {
            if (checkOut == null) throw ApiException.invalidField(INVALID_DATES, "checkOut", "Choose a check-out date.");
            if (!checkOut.isAfter(checkIn)) {
                throw ApiException.invalidField(INVALID_DATES, "checkOut", "Check-out date must be later than the check-in date.");
            }
            if (nights(checkIn, checkOut) > MAX_NIGHTS) {
                throw ApiException.invalidField(INVALID_DATES, "checkOut", "A stay can be at most " + MAX_NIGHTS + " nights.");
            }
            return;
        }
        validateStay(checkIn, checkOut, today, false);
    }

    public static int nights(LocalDate checkIn, LocalDate checkOut) {
        return (int) ChronoUnit.DAYS.between(checkIn, checkOut);
    }

    /** Number of nights multiplied by the nightly rate (FR-005). */
    public static BigDecimal total(BigDecimal nightlyRate, int nights) {
        return nightlyRate.multiply(BigDecimal.valueOf(nights)).setScale(2, RoundingMode.HALF_UP);
    }

    /** FR-008: 24 hours after submission or the start of the check-in date (Asia/Manila), whichever comes first. */
    public static OffsetDateTime expiresAt(OffsetDateTime submittedAt, LocalDate checkIn, ZoneId zone) {
        OffsetDateTime dayLimit = checkIn.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime hourLimit = submittedAt.plusHours(24);
        return hourLimit.isBefore(dayLimit) ? hourLimit : dayLimit;
    }

    /** FR-008: AJ-YYMM-NNNN, e.g. AJ-2611-0042; NNNN restarts every month (Q2). */
    public static String reference(YearMonth month, int number) {
        if (number < 1 || number > 9999) throw new IllegalArgumentException("Reference number out of range: " + number);
        return "AJ-%02d%02d-%04d".formatted(month.getYear() % 100, month.getMonthValue(), number);
    }
}
