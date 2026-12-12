package com.minecraft.backend.difficulty.filters;

import com.minecraft.backend.pipeline.Filter;
import com.minecraft.backend.shared.ApiException;
import com.minecraft.backend.shared.messages.Request;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Checks the level and lowercases it. */
@Component
public class ValidateDifficulty implements Filter<Request<String>, Request<String>> {

    private static final Set<String> LEVELS = Set.of("peaceful", "easy", "normal", "hard");

    @Override
    public Request<String> apply(Request<String> request) {
        String level = request.payload() == null ? "" : request.payload().trim().toLowerCase(Locale.ROOT);
        if (!LEVELS.contains(level)) {
            throw ApiException.badRequest("difficulty must be peaceful, easy, normal or hard");
        }
        return new Request<>(request.server(), level);
    }
}
