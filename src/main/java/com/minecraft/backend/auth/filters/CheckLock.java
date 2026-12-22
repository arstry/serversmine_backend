package com.minecraft.backend.auth.filters;

import com.minecraft.backend.auth.LoginAttempts;
import com.minecraft.backend.auth.messages.Attempt;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import java.time.Duration;
import org.springframework.stereotype.Component;

/** Refuses any login while too many wrong ones keep it locked. */
@Component
public class CheckLock implements Filter<Attempt, Attempt> {

    private final LoginAttempts attempts;

    public CheckLock(LoginAttempts attempts) {
        this.attempts = attempts;
    }

    @Override
    public Attempt apply(Attempt attempt) {
        Duration left = attempts.lockedFor();
        if (left.isPositive()) {
            throw locked(left);
        }
        return attempt;
    }

    /** 429 with the seconds left, for the panel to count down. */
    static ApiException locked(Duration left) {
        long seconds = Math.max(1, (left.toMillis() + 999) / 1000);
        return ApiException.tooManyRequests("Too many wrong logins: locked for " + seconds + "s")
                .with("retryAfter", seconds);
    }
}
