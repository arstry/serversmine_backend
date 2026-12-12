package com.minecraft.backend.pipeline;

/**
 * One step of a pipeline: turns its input into an output and keeps no state,
 * so the same instance can serve any number of requests.
 */
@FunctionalInterface
public interface Filter<I, O> {

    O apply(I input);

    /** This filter followed by {@code next}: the output of one is the input of the other. */
    default <R> Filter<I, R> then(Filter<? super O, ? extends R> next) {
        return input -> next.apply(apply(input));
    }
}
