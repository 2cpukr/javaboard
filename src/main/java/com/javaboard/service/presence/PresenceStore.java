package com.javaboard.service.presence;

import java.time.Instant;

/**
 * Where current visitors are kept, chosen by {@code javaboard.presence.store}: {@code db} ({@link DatabasePresenceStore},
 * default) or {@code redis} ({@link RedisPresenceStore}). Visitors are opaque keys with the time they were last seen.
 */
public interface PresenceStore {

    /** Records that the visitor was seen at this time. */
    void touch(String visitorKey, Instant at);

    /** How many visitors were seen at or after this time. */
    long countSince(Instant since);

    /** Forgets visitors last seen before this time. */
    void removeBefore(Instant before);
}
