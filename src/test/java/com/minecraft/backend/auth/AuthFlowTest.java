package com.minecraft.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minecraft.backend.auth.filters.CheckLock;
import com.minecraft.backend.auth.filters.DefineCredentials;
import com.minecraft.backend.auth.filters.OpenSession;
import com.minecraft.backend.auth.filters.ReadAuthFile;
import com.minecraft.backend.auth.filters.ValidateCredentials;
import com.minecraft.backend.auth.filters.VerifyCredentials;
import com.minecraft.backend.host.HostFiltersTest;
import com.minecraft.backend.host.HostFlow;
import com.minecraft.backend.host.filters.ParseHostMetrics;
import com.minecraft.backend.host.filters.ReadProc;
import com.minecraft.backend.shared.ApiException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.ApplicationArguments;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** The login over HTTP, guarding another flow the way the app does. */
class AuthFlowTest {

    private static final String ADMIN = "{\"username\":\"admin\",\"password\":\"s3cret-pass\"}";

    @TempDir
    Path root;

    private MockMvc mvc;

    @BeforeEach
    void setUp() throws Exception {
        Path file = root.resolve("auth/auth.properties");
        new AuthSeed(file).run((ApplicationArguments) null);
        Files.writeString(file, Files.readString(file).replace("max-attempts=5", "max-attempts=2"));
        var read = new ReadAuthFile(file);
        var sessions = new Sessions(Duration.ofMinutes(30));
        var attempts = new LoginAttempts();
        var encoder = AuthFiltersTest.ENCODER;

        mvc = MockMvcBuilders.standaloneSetup(
                        new AuthFlow(read, sessions, new ValidateCredentials(), new DefineCredentials(file, encoder),
                                new CheckLock(attempts), new VerifyCredentials(encoder, attempts),
                                new OpenSession(sessions)),
                        new HostFlow(HostFiltersTest.fakeProc(Files.createDirectories(root.resolve("proc"))),
                                new ReadProc(Duration.ZERO), new ParseHostMetrics()))
                // The app guards /api/** but AuthConfig.OPEN; the same paths, spelled out
                .addMappedInterceptors(new String[] {"/api/host/**", "/api/auth/logout", "/api/auth/ticket"},
                        new AuthGuard(sessions))
                .setControllerAdvice(new ApiException.Handler())
                .build();
    }

    @Test
    void definesTheAccessOnceThenLogsIn() throws Exception {
        mvc.perform(get("/api/auth")).andExpect(status().isOk()).andExpect(jsonPath("$.defined").value(false));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(ADMIN))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/auth/setup").contentType(MediaType.APPLICATION_JSON).content(ADMIN))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/auth")).andExpect(jsonPath("$.defined").value(true));
        mvc.perform(post("/api/auth/setup").contentType(MediaType.APPLICATION_JSON).content(ADMIN))
                .andExpect(status().isConflict());

        String token = login();
        assertThat(token).hasSizeGreaterThan(40);
    }

    @Test
    void guardsTheApiUntilLoggedInAndAfterLogout() throws Exception {
        define();
        mvc.perform(get("/api/host/metrics")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/host/metrics").header(HttpHeaders.AUTHORIZATION, "Bearer made-up"))
                .andExpect(status().isUnauthorized());

        String token = login();
        mvc.perform(get("/api/host/metrics").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/host/metrics").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void letsOneDownloadInWithATicket() throws Exception {
        define();
        String token = login();
        mvc.perform(post("/api/auth/ticket")).andExpect(status().isUnauthorized());

        String body = mvc.perform(post("/api/auth/ticket").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String ticket = body.replaceAll(".*\"ticket\":\"([^\"]+)\".*", "$1");

        mvc.perform(get("/api/host/metrics").param("ticket", ticket)).andExpect(status().isOk());
        mvc.perform(get("/api/host/metrics").param("ticket", ticket)).andExpect(status().isUnauthorized());
    }

    @Test
    void locksAfterTheWrongLoginsSetOnDisk() throws Exception {
        define();
        String wrong = "{\"username\":\"admin\",\"password\":\"wrong-pass\"}";

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(wrong))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.attemptsLeft").value(1));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(wrong))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.retryAfter").value(900));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(ADMIN))
                .andExpect(status().isTooManyRequests());
    }

    private void define() throws Exception {
        mvc.perform(post("/api/auth/setup").contentType(MediaType.APPLICATION_JSON).content(ADMIN))
                .andExpect(status().isCreated());
    }

    private String login() throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(ADMIN))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return body.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

}
