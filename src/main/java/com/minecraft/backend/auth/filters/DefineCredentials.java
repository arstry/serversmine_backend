package com.minecraft.backend.auth.filters;

import com.minecraft.backend.auth.messages.Attempt;
import com.minecraft.backend.auth.messages.AuthState;
import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.DataFiles;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Writes the user and the hash of the password, only while none is defined.
 * The same step serves a change: empty the password on disk, define it again.
 * Only the two values change; every other line of the file stays.
 */
@Component
public class DefineCredentials implements Filter<Attempt, AuthState> {

    private static final Pattern USERNAME_LINE = Pattern.compile("\\s*username\\s*[=:].*");
    private static final Pattern PASSWORD_LINE = Pattern.compile("\\s*password\\s*[=:].*");

    private final Path file;
    private final PasswordEncoder encoder;

    public DefineCredentials(@Value("${minecraft.auth-file}") Path file, PasswordEncoder encoder) {
        this.file = file;
        this.encoder = encoder;
    }

    @Override
    public AuthState apply(Attempt attempt) {
        if (attempt.file().defined()) {
            throw ApiException.conflict("The access is already defined");
        }
        String username = attempt.credentials().username();
        String hash = encoder.encode(attempt.credentials().password());
        List<String> lines;
        try {
            lines = new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw ApiException.failed("Cannot read " + file + ": " + e.getMessage());
        }
        set(lines, USERNAME_LINE, "username=" + username);
        set(lines, PASSWORD_LINE, "password=" + hash);
        DataFiles.write(file, String.join("\n", lines) + "\n");
        ownerOnly(file);
        return new AuthState(true);
    }

    /** Replaces the key's line in place; a key the file lacks goes at its end. */
    private static void set(List<String> lines, Pattern key, String line) {
        for (int i = 0; i < lines.size(); i++) {
            if (key.matcher(lines.get(i)).matches()) {
                lines.set(i, line);
                return;
            }
        }
        lines.add(line);
    }

    /** The hash is no secret to break easily, still nobody else reads it. */
    static void ownerOnly(Path path) {
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"));
        } catch (IOException | UnsupportedOperationException e) {
            throw ApiException.failed("Cannot protect " + path + ": " + e.getMessage());
        }
    }
}
