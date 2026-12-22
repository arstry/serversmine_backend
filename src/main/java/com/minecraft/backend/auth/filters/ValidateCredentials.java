package com.minecraft.backend.auth.filters;

import com.minecraft.backend.auth.messages.Credentials;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** The user and password being defined: a plain name, a password bcrypt can take whole. */
@Component
public class ValidateCredentials implements Filter<Credentials, Credentials> {

    static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._-]{1,32}");
    static final int MIN_PASSWORD = 8;
    /** bcrypt ignores whatever comes after its first 72 bytes. */
    static final int MAX_PASSWORD_BYTES = 72;

    @Override
    public Credentials apply(Credentials credentials) {
        if (credentials == null || credentials.username() == null
                || !USERNAME.matcher(credentials.username()).matches()) {
            throw ApiException.badRequest("The user takes 1 to 32 letters, digits, dots, dashes or underscores");
        }
        String password = credentials.password();
        if (password == null || password.length() < MIN_PASSWORD) {
            throw ApiException.badRequest("The password takes at least " + MIN_PASSWORD + " characters");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw ApiException.badRequest("The password takes at most " + MAX_PASSWORD_BYTES + " bytes");
        }
        return credentials;
    }
}
