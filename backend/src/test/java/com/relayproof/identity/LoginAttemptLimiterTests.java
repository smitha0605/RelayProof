package com.relayproof.identity;

import com.relayproof.identity.security.LoginAttemptLimiter;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginAttemptLimiterTests {

    private final AtomicReference<Instant> now =
            new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    });

    @Test
    void blocksAfterFiveFailuresUntilTheWindowPasses() {
        for (int attempt = 0; attempt < 4; attempt++) {
            limiter.recordFailure("User@example.test", "10.0.0.1");
        }
        assertFalse(limiter.isBlocked("user@example.test", "10.0.0.1"));

        limiter.recordFailure("user@example.test", "10.0.0.1");
        assertTrue(limiter.isBlocked("user@example.test", "10.0.0.1"));
        assertFalse(limiter.isBlocked("user@example.test", "10.0.0.2"));

        now.set(now.get().plusSeconds(15 * 60));
        assertFalse(limiter.isBlocked("user@example.test", "10.0.0.1"));
    }

    @Test
    void successfulLoginClearsTheCount() {
        for (int attempt = 0; attempt < 5; attempt++) {
            limiter.recordFailure("user@example.test", "10.0.0.1");
        }
        limiter.recordSuccess("user@example.test", "10.0.0.1");
        assertFalse(limiter.isBlocked("user@example.test", "10.0.0.1"));
    }
}
