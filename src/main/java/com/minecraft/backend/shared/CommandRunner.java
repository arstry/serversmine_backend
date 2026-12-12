package com.minecraft.backend.shared;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/** Runs an external command and waits for it. */
public interface CommandRunner {

    /** @param env added to the backend's own environment */
    CommandResult run(List<String> command, Map<String, String> env);

    record CommandResult(int exitCode, String stdout, String stderr) {

        public boolean ok() {
            return exitCode == 0;
        }
    }

    /** The real runner: a child process, bounded by minecraft.command-timeout. */
    @Component
    class Processes implements CommandRunner {
        private final MinecraftSettings settings;

        public Processes(MinecraftSettings settings) {
            this.settings = settings;
        }

        @Override
        public CommandResult run(List<String> command, Map<String, String> env) {
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.environment().putAll(env);
            try {
                Process process = builder.start();
                process.getOutputStream().close();
                CompletableFuture<String> stdout = CompletableFuture.supplyAsync(() -> read(process.getInputStream()));
                CompletableFuture<String> stderr = CompletableFuture.supplyAsync(() -> read(process.getErrorStream()));
                if (!process.waitFor(settings.commandTimeout().toMillis(), TimeUnit.MILLISECONDS)) {
                    process.destroyForcibly();
                    throw ApiException.failed(command.getFirst() + " took longer than " + settings.commandTimeout());
                }
                return new CommandResult(process.exitValue(), stdout.join(), stderr.join());
            } catch (IOException e) {
                throw ApiException.failed("Cannot run " + command.getFirst() + ": " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw ApiException.failed("Interrupted while running " + command.getFirst());
            }
        }

        private static String read(InputStream stream) {
            try (stream) {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
