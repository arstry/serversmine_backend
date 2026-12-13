package com.minecraft.backend.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minecraft.backend.pipeline.Filter;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ServerLocksTest {

    private final ServerLocks locks = new ServerLocks();

    private Filter<String, String> exclusive(Filter<String, String> work) {
        return locks.exclusive(Function.identity(), work);
    }

    @Test
    void refusesASecondActionOnTheSameServer() {
        Filter<String, String> inner = exclusive(name -> "inner");
        Filter<String, String> outer = exclusive(inner::apply);

        assertThatThrownBy(() -> outer.apply("paper"))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).status()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void letsOtherServersRun() {
        Filter<String, String> fabric = exclusive(name -> "fabric done");
        Filter<String, String> paper = exclusive(name -> fabric.apply("fabric"));

        assertThat(paper.apply("paper")).isEqualTo("fabric done");
    }

    @Test
    void releasesTheServerEvenWhenTheActionFails() {
        Filter<String, String> failing = exclusive(name -> {
            throw ApiException.failed("compose failed");
        });

        assertThatThrownBy(() -> failing.apply("paper")).hasMessage("compose failed");
        assertThat(exclusive(name -> "ran").apply("paper")).isEqualTo("ran");
    }
}
