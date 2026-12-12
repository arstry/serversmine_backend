package com.minecraft.backend.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PipelineTest {

    @Test
    void runsFiltersInOrder() {
        Pipeline<String, Integer> pipeline = Pipeline
                .from((String text) -> text.trim())
                .then(String::length)
                .then(length -> length * 10);

        assertThat(pipeline.run("  abc  ")).isEqualTo(30);
    }

    @Test
    void thenLeavesTheOriginalPipelineUnchanged() {
        Pipeline<Integer, Integer> base = Pipeline.from((Integer n) -> n + 1);
        Pipeline<Integer, Integer> doubled = base.then(n -> n * 2);

        assertThat(base.run(1)).isEqualTo(2);
        assertThat(doubled.run(1)).isEqualTo(4);
    }

    @Test
    void stopsAtTheFirstFailingFilter() {
        Pipeline<String, String> pipeline = Pipeline
                .from((String text) -> {
                    if (text.isEmpty()) {
                        throw new IllegalArgumentException("empty input");
                    }
                    return text;
                })
                .then(text -> {
                    throw new AssertionError("must not run");
                });

        assertThatThrownBy(() -> pipeline.run(""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("empty input");
    }
}
