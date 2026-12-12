package com.minecraft.backend.support;

import java.util.List;
import java.util.Map;

/** Runs an external command and waits for it. */
public interface CommandRunner {

    /** @param env added to the backend's own environment */
    CommandResult run(List<String> command, Map<String, String> env);

    record CommandResult(int exitCode, String stdout, String stderr) {

        public boolean ok() {
            return exitCode == 0;
        }
    }
}
