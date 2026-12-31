package com.relayproof.identity.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Blocks a client address from trying an email again after repeated failures.
 * Counts are held in memory, so they reset on restart and are not shared
 * between application instances.
 */
@Component
public class LoginAttemptLimiter {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int PRUNE_THRESHOLD = 10_000;

    private record Failures(int count, Instant windowStart) {
    }

    private final Map<String, Failures> failures = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginAttemptLimiter() {
        this(Clock.systemUTC());
    }

    public LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    public boolean isBlocked(String email, String address) {
        Failures current = failures.get(key(email, address));
        return current != null
                && !expired(current)
                && current.count() >= MAX_FAILURES;
    }

    public void recordFailure(String email, String address) {
        if (failures.size() >= PRUNE_THRESHOLD) {
            failures.values().removeIf(this::expired);
        }
        failures.compute(key(email, address), (key, current) ->
                current == null || expired(current)
                        ? new Failures(1, clock.instant())
                        : new Failures(current.count() + 1, current.windowStart()));
    }

    public void recordSuccess(String email, String address) {
        failures.remove(key(email, address));
    }

    private boolean expired(Failures value) {
        return !clock.instant().isBefore(value.windowStart().plus(WINDOW));
    }

    private String key(String email, String address) {
        return email.trim().toLowerCase(Locale.ROOT) + '|' + address;
    }
}
