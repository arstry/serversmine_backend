package com.minecraft.backend.backups.messages;

import java.time.Instant;

/**
 * One version of the world, a zip in the server's backup volume.
 *
 * @param name    world-&lt;date&gt;_&lt;time&gt;.zip, in UTC: the names sort by age
 * @param size    bytes
 * @param created when it was written
 */
public record Backup(String name, long size, Instant created) {
}
