package com.minecraft.backend.auth;

import com.minecraft.backend.shared.DataFiles;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * On startup, an empty auth volume gets the file with no access defined and
 * the default limits; an existing file is never replaced.
 */
@Component
public class AuthSeed implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AuthSeed.class);

    private final Path file;

    public AuthSeed(@Value("${minecraft.auth-file}") Path file) {
        this.file = file;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (Files.exists(file)) {
            return;
        }
        try (InputStream template = new ClassPathResource("auth.properties").getInputStream()) {
            DataFiles.write(file, template);
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
            log.info("Created {}: define the access from the panel", file);
        } catch (IOException | RuntimeException e) {
            log.warn("Cannot create {}: {}", file, e.getMessage());
        }
    }
}
