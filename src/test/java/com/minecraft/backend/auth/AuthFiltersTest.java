package com.minecraft.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minecraft.backend.auth.filters.CheckLock;
import com.minecraft.backend.auth.filters.DefineCredentials;
import com.minecraft.backend.auth.filters.ReadAuthFile;
import com.minecraft.backend.auth.filters.ValidateCredentials;
import com.minecraft.backend.auth.filters.VerifyCredentials;
import com.minecraft.backend.auth.messages.Attempt;
import com.minecraft.backend.auth.messages.Credentials;
import com.minecraft.backend.shared.ApiException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.ApplicationArguments;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class AuthFiltersTest {

    static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder(4);

    @TempDir
    Path root;

    private Path file;
    private ReadAuthFile read;

    @BeforeEach
    void setUp() {
        file = root.resolve("auth/auth.properties");
        new AuthSeed(file).run((ApplicationArguments) null);
        read = new ReadAuthFile(file);
    }

    @Test
    void seedsAnUndefinedAccessWithTheDefaultLimits() throws Exception {
        var auth = read.read();

        assertThat(auth.defined()).isFalse();
        assertThat(auth.maxAttempts()).isEqualTo(5);
        assertThat(auth.lockTime()).isEqualTo(Duration.ofMinutes(15));
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(file))).isEqualTo("rw-------");
    }

    @Test
    void definesOnlyTheValuesAndKeepsTheRestOfTheFile() throws Exception {
        define("admin", "s3cret-pass");

        String content = Files.readString(file);
        assertThat(content).contains("username=admin\n", "max-attempts=5\n", "lock-time=15m\n",
                "# Access to the panel");
        assertThat(content).doesNotContain("s3cret-pass");
        String hash = read.read().passwordHash();
        assertThat(content).contains("password=" + hash + "\n");
        assertThat(ENCODER.matches("s3cret-pass", hash)).isTrue();
        assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(file))).isEqualTo("rw-------");
    }

    @Test
    void definesOnceUntilThePasswordIsEmptiedOnDisk() throws Exception {
        define("admin", "s3cret-pass");

        assertThatThrownBy(() -> define("other", "another-pass"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.status()).isEqualTo(HttpStatus.CONFLICT));

        Files.writeString(file, Files.readString(file).replaceAll("password=.*", "password="));
        define("other", "another-pass");
        assertThat(read.read().username()).isEqualTo("other");
    }

    @Test
    void refusesWeakOrOddCredentials() {
        var validate = new ValidateCredentials();

        assertThatThrownBy(() -> validate.apply(new Credentials("ad min", "s3cret-pass")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> validate.apply(new Credentials("admin", "short")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> validate.apply(new Credentials("admin", "x".repeat(73))))
                .isInstanceOf(ApiException.class);
        assertThat(validate.apply(new Credentials("admin", "s3cret-pass")).username()).isEqualTo("admin");
    }

    @Test
    void refusesAPlainPasswordOrBadLimitsOnDisk() throws Exception {
        String seeded = Files.readString(file);

        Files.writeString(file, seeded.replace("password=", "password=plain"));
        assertThatThrownBy(read::read).hasMessageContaining("not a bcrypt hash");

        Files.writeString(file, seeded.replace("max-attempts=5", "max-attempts=0"));
        assertThatThrownBy(read::read).hasMessageContaining("max-attempts");

        Files.writeString(file, seeded.replace("lock-time=15m", "lock-time=soon"));
        assertThatThrownBy(read::read).hasMessageContaining("lock-time");
    }

    @Test
    void locksAfterTheWrongLoginsSetOnDiskForTheTimeSetOnDisk() throws Exception {
        define("admin", "s3cret-pass");
        Files.writeString(file, Files.readString(file)
                .replace("max-attempts=5", "max-attempts=2").replace("lock-time=15m", "lock-time=30s"));
        var clock = new MutableClock();
        var attempts = new LoginAttempts(clock);
        var check = new CheckLock(attempts);
        var verify = new VerifyCredentials(ENCODER, attempts);

        assertThatThrownBy(() -> verify.apply(check.apply(read.apply(new Credentials("admin", "wrong-pass")))))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(e.properties()).containsEntry("attemptsLeft", 1);
                });
        assertThatThrownBy(() -> verify.apply(check.apply(read.apply(new Credentials("root", "s3cret-pass")))))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(e.properties()).containsEntry("retryAfter", 30L);
                });
        // Locked: even the right pair is refused
        assertThatThrownBy(() -> check.apply(read.apply(new Credentials("admin", "s3cret-pass"))))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));

        clock.advance(Duration.ofSeconds(31));
        Attempt ok = verify.apply(check.apply(read.apply(new Credentials("admin", "s3cret-pass"))));
        assertThat(ok.credentials().username()).isEqualTo("admin");
    }

    @Test
    void sessionsEndWhenIdleAndTicketsServeOnce() {
        var clock = new MutableClock();
        var sessions = new Sessions(Duration.ofMinutes(30), clock);

        String token = sessions.open();
        clock.advance(Duration.ofMinutes(20));
        assertThat(sessions.use(token)).isTrue();
        clock.advance(Duration.ofMinutes(20));
        assertThat(sessions.use(token)).isTrue();
        clock.advance(Duration.ofMinutes(31));
        assertThat(sessions.use(token)).isFalse();
        assertThat(sessions.use("made-up")).isFalse();

        String ticket = sessions.ticket();
        assertThat(sessions.redeem(ticket)).isTrue();
        assertThat(sessions.redeem(ticket)).isFalse();
        String late = sessions.ticket();
        clock.advance(Sessions.TICKET_LIFE.plusSeconds(1));
        assertThat(sessions.redeem(late)).isFalse();
    }

    private void define(String username, String password) {
        new DefineCredentials(file, ENCODER).apply(read.apply(new Credentials(username, password)));
    }

    static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-16T12:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }
}
