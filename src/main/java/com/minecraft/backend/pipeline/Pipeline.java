package com.minecraft.backend.pipeline;

import java.util.Objects;

/**
 * A chain of filters joined by pipes. Built once and immutable: each
 * {@link #then} returns a new pipeline and {@link #run} holds no state.
 */
public final class Pipeline<I, O> {

    private final Filter<I, O> chain;

    private Pipeline(Filter<I, O> chain) {
        this.chain = chain;
    }

    public static <I, O> Pipeline<I, O> from(Filter<I, O> first) {
        return new Pipeline<>(Objects.requireNonNull(first, "first"));
    }

    public <R> Pipeline<I, R> then(Filter<? super O, ? extends R> next) {
        Objects.requireNonNull(next, "next");
        return new Pipeline<>(chain.then(next));
    }

    public O run(I input) {
        return chain.apply(input);
    }
}
