package edu.cit.lobitana.ajapartelle.common.security;

import edu.cit.lobitana.ajapartelle.support.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Sliding-window limiter behind the 429 answers on sign-in and forgot password (hardening, ISS-01). */
class RateLimiterTest {
    private static final Duration WINDOW = Duration.ofMinutes(15);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-05T01:00:00Z"), ZoneId.of("Asia/Manila"));
    private final RateLimiter limiter = new RateLimiter(clock);

    @Test
    void allowsUpToTheLimitThenRefusesWithTheTimeLeft() {
        for (int i = 0; i < 10; i++) {
            assertThat(limiter.tryAcquire("login|10.0.0.1", 10, WINDOW)).isEmpty();
            clock.advance(Duration.ofSeconds(30));
        }
        // The first attempt was 300 seconds ago, so it leaves the 15-minute window in 600 seconds.
        Optional<Duration> wait = limiter.tryAcquire("login|10.0.0.1", 10, WINDOW);
        assertThat(wait).contains(Duration.ofSeconds(600));
    }

    @Test
    void aRefusedRequestDoesNotExtendTheWait() {
        for (int i = 0; i < 3; i++) limiter.tryAcquire("k", 3, WINDOW);
        assertThat(limiter.tryAcquire("k", 3, WINDOW)).contains(WINDOW);
        clock.advance(Duration.ofMinutes(5));
        assertThat(limiter.tryAcquire("k", 3, WINDOW)).contains(Duration.ofMinutes(10));
        clock.advance(Duration.ofMinutes(10));
        assertThat(limiter.tryAcquire("k", 3, WINDOW)).isEmpty();
    }

    @Test
    void theWindowSlides() {
        limiter.tryAcquire("k", 2, WINDOW);
        clock.advance(Duration.ofMinutes(10));
        limiter.tryAcquire("k", 2, WINDOW);
        assertThat(limiter.tryAcquire("k", 2, WINDOW)).isPresent();
        clock.advance(Duration.ofMinutes(5)); // the first request has just left the window
        assertThat(limiter.tryAcquire("k", 2, WINDOW)).isEmpty();
        assertThat(limiter.tryAcquire("k", 2, WINDOW)).isPresent();
    }

    @Test
    void keysAreCountedSeparately() {
        for (int i = 0; i < 5; i++) limiter.tryAcquire("forgot-password|10.0.0.1", 5, Duration.ofHours(1));
        assertThat(limiter.tryAcquire("forgot-password|10.0.0.1", 5, Duration.ofHours(1))).isPresent();
        assertThat(limiter.tryAcquire("forgot-password|10.0.0.2", 5, Duration.ofHours(1))).isEmpty();
        assertThat(limiter.tryAcquire("login|10.0.0.1", 5, Duration.ofHours(1))).isEmpty();
    }

    @Test
    void theWaitIsAtLeastOneSecond() {
        limiter.tryAcquire("k", 1, WINDOW);
        clock.advance(WINDOW.minusMillis(200));
        assertThat(limiter.tryAcquire("k", 1, WINDOW)).contains(Duration.ofSeconds(1));
    }

    @Test
    void aReleasedRequestNoLongerCounts() {
        RateLimiter.Result first = limiter.acquire("k", 2, WINDOW);
        assertThat(first.allowed()).isTrue();
        limiter.release("k", first.recordedAt());
        limiter.acquire("k", 2, WINDOW);
        assertThat(limiter.acquire("k", 2, WINDOW).allowed()).isTrue();
        RateLimiter.Result refused = limiter.acquire("k", 2, WINDOW);
        assertThat(refused.allowed()).isFalse();
        assertThat(refused.retryAfter()).isEqualTo(WINDOW);
    }

    @Test
    void releasingTheOnlyRequestDropsTheKey() {
        RateLimiter.Result only = limiter.acquire("k", 5, WINDOW);
        limiter.release("k", only.recordedAt());
        assertThat(limiter.trackedKeys()).isZero();
    }

    @Test
    void staleKeysArePurged() {
        limiter.tryAcquire("old", 10, WINDOW);
        clock.advance(Duration.ofMinutes(20));
        limiter.tryAcquire("new", 10, WINDOW);
        limiter.purgeStale();
        assertThat(limiter.trackedKeys()).isEqualTo(1);
    }
}
