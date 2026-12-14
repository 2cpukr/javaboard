package com.javaboard.service.system;

import java.time.Instant;

/**
 * One in-memory queue on this server, as the system status screen shows it.
 *
 * @param label     what it keeps (e.g. "조회수")
 * @param pending   items kept in memory, not written yet
 * @param written   items written since the server started
 * @param dropped   items given up since the server started (queue full, or gone before written)
 * @param lastWrite when it last wrote without an error, {@code null} if never
 * @param lastFailure when a write last failed, {@code null} if never
 * @param lastError the error of that failure
 */
public record QueueStatus(String label, long pending, long written, long dropped, Instant lastWrite,
                          Instant lastFailure, String lastError) {
}
