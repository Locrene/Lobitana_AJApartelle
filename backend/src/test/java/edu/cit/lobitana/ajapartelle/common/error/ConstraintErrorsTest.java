package edu.cit.lobitana.ajapartelle.common.error;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/** Constraint violations become the right API error (B0); EMAIL_TAKEN keeps working (Increment 1 regression). */
class ConstraintErrorsTest {

    private static ConstraintErrors.Mapped map(String sqlState, String message) {
        SQLException sql = new SQLException(message, sqlState);
        return ConstraintErrors.map(new DataIntegrityViolationException("could not execute statement",
                new RuntimeException("wrapper", sql)));
    }

    @Test
    void duplicateEmailIsEmailTaken() {
        var m = map("23505", "ERROR: duplicate key value violates unique constraint \"ux_users_email_lower\"");
        assertThat(m.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(m.error().code()).isEqualTo("EMAIL_TAKEN");
    }

    @Test
    void overlappingBookingIsRoomNotAvailable() {
        var m = map("23P01", "ERROR: conflicting key value violates exclusion constraint \"ex_bookings_room_dates\"");
        assertThat(m.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(m.error().code()).isEqualTo("ROOM_NOT_AVAILABLE");
        assertThat(m.error().message()).contains("no longer available");
    }

    @Test
    void roomNumberAndRoomTypeNameDuplicates() {
        assertThat(map("23505", "violates unique constraint \"uq_rooms_room_number\"").error().code())
                .isEqualTo("ROOM_NUMBER_TAKEN");
        assertThat(map("23505", "violates unique constraint \"ux_room_types_name_lower\"").error().code())
                .isEqualTo("ROOM_TYPE_NAME_TAKEN");
    }

    @Test
    void unknownUniqueOrForeignKeyIsAGenericConflictNotEmailTaken() {
        var unique = map("23505", "violates unique constraint \"uq_bookings_reference\"");
        assertThat(unique.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(unique.error().code()).isEqualTo("CONFLICT");
        assertThat(map("23503", "violates foreign key constraint \"bookings_room_id_fkey\"").error().code())
                .isEqualTo("CONFLICT");
    }

    @Test
    void checkAndNotNullViolationsAreBadRequests() {
        var check = map("23514", "new row for relation \"bookings\" violates check constraint \"chk_bookings_mobile\"");
        assertThat(check.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(map("23502", "null value in column \"guest_name\" violates not-null constraint").status())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void exceptionWithoutSqlCauseIsAGenericConflict() {
        var m = ConstraintErrors.map(new DataIntegrityViolationException("no cause"));
        assertThat(m.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(m.error().code()).isEqualTo("CONFLICT");
    }
}
