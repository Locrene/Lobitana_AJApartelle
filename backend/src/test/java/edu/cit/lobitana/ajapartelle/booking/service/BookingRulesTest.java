package edu.cit.lobitana.ajapartelle.booking.service;

import edu.cit.lobitana.ajapartelle.common.error.ApiException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.*;

/** Date rules (FR-003, Q1, Q12), price (FR-005), expiry (FR-008) and reference format (FR-008, Q2). */
class BookingRulesTest {
    private static final ZoneId MANILA = ZoneId.of("Asia/Manila");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 26);

    private static ApiException rejected(LocalDate in, LocalDate out, boolean online) {
        return catchThrowableOfType(() -> BookingRules.validateStay(in, out, TODAY, online), ApiException.class);
    }

    @Test
    void acceptsAValidStay() {
        assertThatNoException().isThrownBy(() -> BookingRules.validateStay(TODAY.plusDays(1), TODAY.plusDays(3), TODAY, true));
        // FR-003 allows today; only online requests need tomorrow (Q1).
        assertThatNoException().isThrownBy(() -> BookingRules.validateStay(TODAY, TODAY.plusDays(1), TODAY, false));
    }

    @Test
    void checkOutMustBeLaterThanCheckIn() {
        ApiException same = rejected(TODAY.plusDays(2), TODAY.plusDays(2), false);
        assertThat(same.getCode()).isEqualTo("INVALID_DATES");
        assertThat(same.getFieldErrors()).containsKey("checkOut");
        assertThat(rejected(TODAY.plusDays(3), TODAY.plusDays(2), false).getFieldErrors()).containsKey("checkOut");
    }

    @Test
    void checkInCannotBeInThePast() {
        assertThat(rejected(TODAY.minusDays(1), TODAY.plusDays(1), false).getFieldErrors())
                .containsEntry("checkIn", "Check-in date cannot be in the past.");
    }

    @Test
    void onlineRequestsCannotStartToday() {
        assertThat(rejected(TODAY, TODAY.plusDays(1), true).getFieldErrors().get("checkIn")).contains("Same-day");
    }

    @Test
    void stayLengthAndHorizonAreLimited() {
        assertThatNoException().isThrownBy(() ->
                BookingRules.validateStay(TODAY.plusDays(1), TODAY.plusDays(91), TODAY, true)); // exactly 90 nights
        assertThat(rejected(TODAY.plusDays(1), TODAY.plusDays(92), true).getFieldErrors()).containsKey("checkOut");
        assertThatNoException().isThrownBy(() ->
                BookingRules.validateStay(TODAY.plusDays(365), TODAY.plusDays(366), TODAY, true));
        assertThat(rejected(TODAY.plusDays(366), TODAY.plusDays(367), true).getFieldErrors()).containsKey("checkIn");
    }

    @Test
    void anUnchangedCheckInMayStayInThePastWhenAStayIsChanged() {
        LocalDate yesterday = TODAY.minusDays(1);
        // FR-018 decision: a late arrival extends the check-out; its past check-in is kept.
        assertThatNoException().isThrownBy(() -> BookingRules.validateChange(yesterday, yesterday, TODAY.plusDays(2), TODAY));
        // Check-out rules still apply.
        assertThat(catchThrowableOfType(() -> BookingRules.validateChange(yesterday, yesterday, yesterday, TODAY),
                ApiException.class).getFieldErrors()).containsKey("checkOut");
        assertThat(catchThrowableOfType(() -> BookingRules.validateChange(yesterday, yesterday, yesterday.plusDays(91), TODAY),
                ApiException.class).getFieldErrors()).containsKey("checkOut");
        // A new check-in date follows FR-003: not before today.
        assertThat(catchThrowableOfType(() -> BookingRules.validateChange(yesterday, TODAY.minusDays(2), TODAY.plusDays(1), TODAY),
                ApiException.class).getFieldErrors()).containsKey("checkIn");
        assertThatNoException().isThrownBy(() -> BookingRules.validateChange(yesterday, TODAY, TODAY.plusDays(1), TODAY));
    }

    @Test
    void totalIsNightsTimesRate() {
        assertThat(BookingRules.nights(TODAY, TODAY.plusDays(3))).isEqualTo(3);
        assertThat(BookingRules.total(new BigDecimal("1500.50"), 3)).isEqualByComparingTo("4501.50");
        assertThat(BookingRules.total(new BigDecimal("1500"), 2).scale()).isEqualTo(2);
    }

    @Test
    void expiryIsTwentyFourHoursWhenCheckInIsLater() {
        OffsetDateTime submitted = OffsetDateTime.of(2026, 11, 26, 10, 0, 0, 0, ZoneOffset.ofHours(8));
        assertThat(BookingRules.expiresAt(submitted, TODAY.plusDays(5), MANILA)).isEqualTo(submitted.plusHours(24));
    }

    @Test
    void expiryIsStartOfCheckInDateWhenThatComesFirst() {
        OffsetDateTime submitted = OffsetDateTime.of(2026, 11, 26, 20, 0, 0, 0, ZoneOffset.ofHours(8));
        OffsetDateTime expected = OffsetDateTime.of(2026, 11, 27, 0, 0, 0, 0, ZoneOffset.ofHours(8));
        assertThat(BookingRules.expiresAt(submitted, TODAY.plusDays(1), MANILA).toInstant()).isEqualTo(expected.toInstant());
        // Same rule when the submission time is given in UTC: midnight Manila is 16:00 UTC the day before.
        OffsetDateTime submittedUtc = submitted.withOffsetSameInstant(ZoneOffset.UTC);
        assertThat(BookingRules.expiresAt(submittedUtc, TODAY.plusDays(1), MANILA).toInstant()).isEqualTo(expected.toInstant());
    }

    @Test
    void referenceHasFormatAjYymmNnnn() {
        assertThat(BookingRules.reference(YearMonth.of(2026, 11), 42)).isEqualTo("AJ-2611-0042");
        assertThat(BookingRules.reference(YearMonth.of(2027, 1), 1)).isEqualTo("AJ-2701-0001");
        assertThat(BookingRules.reference(YearMonth.of(2026, 12), 9999)).isEqualTo("AJ-2612-9999");
        assertThatIllegalArgumentException().isThrownBy(() -> BookingRules.reference(YearMonth.of(2026, 12), 10000));
    }
}
