package edu.cit.lobitana.ajapartelle.common.error;

import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/** A deadlock or lock failure between two simultaneous changes is a 409 "try again", not a 500. */
class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void deadlockBecomesConflictTryAgain() {
        var res = handler.handleConcurrency(new CannotAcquireLockException("could not execute statement",
                new SQLException("ERROR: deadlock detected", "40P01")));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(res.getBody().code()).isEqualTo("CONCURRENT_CHANGE");
        assertThat(handler.handleConcurrency(new PessimisticLockingFailureException("lock timeout"))
                .getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }
}
