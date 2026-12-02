package edu.cit.lobitana.ajapartelle.common.error;

import org.springframework.http.HttpStatus;

import java.sql.SQLException;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a database constraint violation into the API error the user should see (Appendix E).
 * The services check most rules first; these constraints are the safety net for races, so each
 * named constraint gets its own message, e.g. an overlapping booking becomes 409 ROOM_NOT_AVAILABLE (FR-009).
 * The constraint name is read from the PostgreSQL message, which does not depend on the Hibernate version.
 */
public final class ConstraintErrors {
    private static final Pattern CONSTRAINT = Pattern.compile("constraint \"([^\"]+)\"");

    private static final ApiError DUPLICATE_REQUEST = new ApiError("DUPLICATE_REQUEST",
            "This entry was already saved. Please reload the page to see it.");

    private static final Map<String, ApiError> BY_CONSTRAINT = Map.of(
            "uq_payments_client_request_id", DUPLICATE_REQUEST,
            "uq_expenses_client_request_id", DUPLICATE_REQUEST,
            "ux_users_email_lower", new ApiError("EMAIL_TAKEN", "An account with this email already exists."),
            "ex_bookings_room_dates", new ApiError("ROOM_NOT_AVAILABLE",
                    "Sorry, this room is no longer available for those dates. Please choose other dates or another room."),
            "uq_rooms_room_number", new ApiError("ROOM_NUMBER_TAKEN", "Another room already has this room number."),
            "ux_room_types_name_lower", new ApiError("ROOM_TYPE_NAME_TAKEN", "Another room type already has this name."));

    private ConstraintErrors() {}

    /** The mapped status and error for an exception whose cause chain holds a constraint violation. */
    public static Mapped map(Throwable ex) {
        SQLException sql = findSqlException(ex);
        String state = sql == null ? null : sql.getSQLState();
        String constraint = sql == null ? null : constraintName(sql.getMessage());

        ApiError known = constraint == null ? null : BY_CONSTRAINT.get(constraint);
        if (known != null) return new Mapped(HttpStatus.CONFLICT, known);
        if ("23514".equals(state) || "23502".equals(state)) {
            // CHECK or NOT NULL: the request slipped past validation with a value the database refuses.
            return new Mapped(HttpStatus.BAD_REQUEST, new ApiError("BAD_REQUEST", "The request contains an invalid value."));
        }
        return new Mapped(HttpStatus.CONFLICT, new ApiError("CONFLICT", "This change conflicts with data that already exists."));
    }

    static String constraintName(String message) {
        if (message == null) return null;
        Matcher m = CONSTRAINT.matcher(message);
        return m.find() ? m.group(1) : null;
    }

    private static SQLException findSqlException(Throwable ex) {
        SQLException found = null;
        for (Throwable t = ex; t != null && t != t.getCause(); t = t.getCause()) {
            if (t instanceof SQLException s && s.getSQLState() != null) found = s; // keep the deepest
        }
        return found;
    }

    public record Mapped(HttpStatus status, ApiError error) {}
}
