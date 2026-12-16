package com.minecraft.backend.auth.filters;

import com.minecraft.backend.auth.LoginAttempts;
import com.minecraft.backend.auth.messages.Attempt;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Checks user and password against the disk. A wrong pair counts towards the
 * lock, and the reply never tells which of the two was wrong.
 */
@Component
public class VerifyCredentials implements Filter<Attempt, Attempt> {

    private final PasswordEncoder encoder;
    private final LoginAttempts attempts;

    public VerifyCredentials(PasswordEncoder encoder, LoginAttempts attempts) {
        this.encoder = encoder;
        this.attempts = attempts;
    }

    @Override
    public Attempt apply(Attempt attempt) {
        var file = attempt.file();
        if (!file.defined()) {
            throw ApiException.conflict("Define the access first");
        }
        String username = attempt.credentials() == null ? null : attempt.credentials().username();
        String password = attempt.credentials() == null ? null : attempt.credentials().password();
        // The hash is checked even for a wrong user: both take the same time
        boolean passwordOk = password != null && encoder.matches(password, file.passwordHash());
        boolean userOk = username != null && MessageDigest.isEqual(
                username.getBytes(StandardCharsets.UTF_8), file.username().getBytes(StandardCharsets.UTF_8));
        if (passwordOk && userOk) {
            attempts.reset();
            return attempt;
        }
        int left = attempts.fail(file.maxAttempts(), file.lockTime());
        if (left == 0) {
            throw CheckLock.locked(file.lockTime());
        }
        throw ApiException.unauthorized("Wrong user or password").with("attemptsLeft", left);
    }
}
