package com.minecraft.backend.auth;

import com.minecraft.backend.auth.filters.CheckLock;
import com.minecraft.backend.auth.filters.DefineCredentials;
import com.minecraft.backend.auth.filters.OpenSession;
import com.minecraft.backend.auth.filters.ReadAuthFile;
import com.minecraft.backend.auth.filters.ValidateCredentials;
import com.minecraft.backend.auth.filters.VerifyCredentials;
import com.minecraft.backend.auth.messages.AuthState;
import com.minecraft.backend.auth.messages.Credentials;
import com.minecraft.backend.auth.messages.Session;
import com.minecraft.backend.auth.messages.Ticket;
import com.minecraft.backend.pipeline.Pipeline;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The panel's single login. GET tells whether the access exists; setup defines
 * it (validate → read → hash and write, only while undefined); login checks it
 * (read → lock → verify → open a session). Logout and ticket need a login.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthFlow {

    private final ReadAuthFile read;
    private final Sessions sessions;
    private final Pipeline<Credentials, AuthState> setup;
    private final Pipeline<Credentials, Session> login;

    public AuthFlow(ReadAuthFile read, Sessions sessions, ValidateCredentials validate, DefineCredentials define,
            CheckLock checkLock, VerifyCredentials verify, OpenSession open) {
        this.read = read;
        this.sessions = sessions;
        this.setup = Pipeline.from(validate).then(read).then(define);
        this.login = Pipeline.from(read).then(checkLock).then(verify).then(open);
    }

    @GetMapping
    public AuthState state() {
        return new AuthState(read.read().defined());
    }

    /** One at a time: two forms sent together cannot both define the access. */
    @PostMapping("/setup")
    @ResponseStatus(HttpStatus.CREATED)
    public synchronized AuthState setup(@RequestBody Credentials credentials) {
        return setup.run(credentials);
    }

    @PostMapping("/login")
    public Session login(@RequestBody Credentials credentials) {
        return login.run(credentials);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        sessions.close(AuthGuard.bearer(authorization));
    }

    @PostMapping("/ticket")
    public Ticket ticket() {
        return new Ticket(sessions.ticket());
    }
}
