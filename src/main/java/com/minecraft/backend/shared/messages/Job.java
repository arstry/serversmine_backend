package com.minecraft.backend.shared.messages;

/** A request once its server has been resolved. */
public record Job<T>(Server server, T payload) {

    public <R> Job<R> with(R next) {
        return new Job<>(server, next);
    }
}
