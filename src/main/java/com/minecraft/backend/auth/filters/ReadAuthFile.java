package com.minecraft.backend.auth.filters;

import com.minecraft.backend.auth.messages.Attempt;
import com.minecraft.backend.auth.messages.AuthFile;
import com.minecraft.backend.auth.messages.Credentials;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.stereotype.Component;

/**
 * Credentials → the same, beside the access on disk. Read on every call, so
 * a change to the limits counts from the next login.
 */
@Component
public class ReadAuthFile implements Filter<Credentials, Attempt> {

    /** What bcrypt produces: anything else in "password" is not a hash. */
    static final Pattern BCRYPT = Pattern.compile("\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}");

    private final Path file;

    public ReadAuthFile(@Value("${minecraft.auth-file}") Path file) {
        this.file = file;
    }

    @Override
    public Attempt apply(Credentials credentials) {
        return new Attempt(credentials, read());
    }

    public AuthFile read() {
        Properties values = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            values.load(reader);
        } catch (IOException e) {
            throw ApiException.failed("Cannot read " + file + ": " + e.getMessage());
        }
        String hash = values.getProperty("password", "").trim();
        if (!hash.isEmpty() && !BCRYPT.matcher(hash).matches()) {
            throw ApiException.failed(file.getFileName()
                    + ": password is not a bcrypt hash; empty it to define the access again");
        }
        return new AuthFile(values.getProperty("username", "").trim(), hash,
                maxAttempts(values.getProperty("max-attempts", "")),
                lockTime(values.getProperty("lock-time", "")));
    }

    private int maxAttempts(String value) {
        try {
            int max = Integer.parseInt(value.trim());
            if (max >= 1) {
                return max;
            }
        } catch (NumberFormatException e) {
            // Reported below
        }
        throw ApiException.failed(file.getFileName() + ": max-attempts must be a whole number of at least 1");
    }

    private Duration lockTime(String value) {
        try {
            Duration time = DurationStyle.detectAndParse(value.trim());
            if (time.isPositive()) {
                return time;
            }
        } catch (IllegalArgumentException e) {
            // Reported below
        }
        throw ApiException.failed(file.getFileName() + ": lock-time must be a duration such as 30s, 15m or 1h");
    }
}
