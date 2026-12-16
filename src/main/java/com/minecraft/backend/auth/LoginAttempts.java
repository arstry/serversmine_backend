package com.minecraft.backend.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Wrong logins in a row, for the single user, from anywhere: enough of them
 * lock the login for a while. Kept in memory; the limits come from disk.
 */
@Component
public class LoginAttempts {

    private final Clock clock;
    private int failures;
    private Instant lockedUntil = Instant.MIN;

    @Autowired
    public LoginAttempts() {
        this(Clock.systemUTC());
    }

    public LoginAttempts(Clock clock) {
        this.clock = clock;
    }

    /** How long the login stays locked; zero when it is open. */
    public synchronized Duration lockedFor() {
        Duration left = Duration.between(clock.instant(), lockedUntil);
        return left.isNegative() ? Duration.ZERO : left;
    }

    /**
     * Counts a wrong login. The one that reaches {@code maxAttempts} locks the
     * login for {@code lockTime} and starts the count over.
     *
     * @return wrong logins left before the lock; zero when this one locked it
     */
    public synchronized int fail(int maxAttempts, Duration lockTime) {
        failures++;
        if (failures < maxAttempts) {
            return maxAttempts - failures;
        }
        failures = 0;
        lockedUntil = clock.instant().plus(lockTime);
        return 0;
    }

    public synchronized void reset() {
        failures = 0;
    }
}
