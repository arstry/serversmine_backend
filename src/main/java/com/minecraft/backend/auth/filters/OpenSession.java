package com.minecraft.backend.auth.filters;

import com.minecraft.backend.auth.Sessions;
import com.minecraft.backend.auth.messages.Attempt;
import com.minecraft.backend.auth.messages.Session;
import com.minecraft.backend.pipeline.Filter;
import org.springframework.stereotype.Component;

/** A login that passed → a new token for it. */
@Component
public class OpenSession implements Filter<Attempt, Session> {

    private final Sessions sessions;

    public OpenSession(Sessions sessions) {
        this.sessions = sessions;
    }

    @Override
    public Session apply(Attempt attempt) {
        return new Session(sessions.open());
    }
}
