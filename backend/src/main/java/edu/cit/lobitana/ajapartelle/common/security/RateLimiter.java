package edu.cit.lobitana.ajapartelle.common.security;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Small in-memory sliding-window rate limiter (hardening, ISS-01). Each key (for example "login|203.0.113.7") keeps
 * the times of its requests inside the window; a request over the limit is refused with the time left until the
 * oldest one leaves the window. Nothing is stored in the database or shared between server instances, which fits
 * the single backend this project runs (NFR-24). No paid service or extra library is needed.
 */
@Component
public class RateLimiter {
    private final Clock clock;
    private final Map<String, Deque<Instant>> hits = new ConcurrentHashMap<>();
    /** Longest window seen so far; stale keys older than this are dropped by {@link #purgeStale()}. */
    private final AtomicReference<Duration> longestWindow = new AtomicReference<>(Duration.ZERO);

    public RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /**
     * Outcome of {@link #acquire}: allowed (with the time recorded, so the request can be given back with
     * {@link #release}) or refused (with how long to wait, at least one second).
     */
    public record Result(boolean allowed, Instant recordedAt, Duration retryAfter) {}

    /** Records one request for the key when it is allowed; a refused request is not recorded. */
    public Result acquire(String key, int limit, Duration window) {
        longestWindow.accumulateAndGet(window, (a, b) -> a.compareTo(b) >= 0 ? a : b);
        Instant now = clock.instant();
        Instant cutoff = now.minus(window);
        Duration[] wait = new Duration[1];
        // compute() runs atomically per key, so concurrent requests from one address are counted exactly.
        hits.compute(key, (k, times) -> {
            Deque<Instant> q = times == null ? new ArrayDeque<>() : times;
            while (!q.isEmpty() && !q.peekFirst().isAfter(cutoff)) q.pollFirst();
            if (q.size() >= limit) {
                wait[0] = Duration.between(now, q.peekFirst().plus(window));
            } else {
                q.addLast(now);
            }
            return q;
        });
        if (wait[0] == null) return new Result(true, now, null);
        return new Result(false, null, wait[0].compareTo(Duration.ofSeconds(1)) < 0 ? Duration.ofSeconds(1) : wait[0]);
    }

    /** Same as {@link #acquire}, for callers that never give a request back: empty when allowed, else the wait. */
    public Optional<Duration> tryAcquire(String key, int limit, Duration window) {
        Result result = acquire(key, limit, window);
        return result.allowed() ? Optional.empty() : Optional.of(result.retryAfter());
    }

    /** Gives back a request recorded by {@link #acquire}, so it no longer counts (e.g. a successful sign-in). */
    public void release(String key, Instant recordedAt) {
        hits.computeIfPresent(key, (k, q) -> {
            q.removeLastOccurrence(recordedAt);
            return q.isEmpty() ? null : q;
        });
    }

    /** Drops keys with no request inside the longest window, so the map does not grow without bound. */
    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT10M")
    public void purgeStale() {
        Instant cutoff = clock.instant().minus(longestWindow.get());
        for (String key : hits.keySet()) {
            hits.computeIfPresent(key, (k, q) -> q.isEmpty() || !q.peekLast().isAfter(cutoff) ? null : q);
        }
    }

    /** Number of keys currently tracked (for tests). */
    int trackedKeys() {
        return hits.size();
    }
}
