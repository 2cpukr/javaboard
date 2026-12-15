package com.javaboard.service.presence;

import java.time.Instant;

/**
 * Where current visitors are kept, chosen by {@code javaboard.presence.store}: {@code db} ({@link DatabasePresenceStore},
 * default) or {@code redis} ({@link RedisPresenceStore}). Visitors are opaque keys with the time they were last seen;
 * a member's key starts with {@value #MEMBER_PREFIX} (a guest's is lowercase hexadecimal, so it never does).
 */
public interface PresenceStore {

    String MEMBER_PREFIX = "m";

    /** Visitors seen within the window, and how many of them are members. */
    record Count(long all, long members) {
    }

    /** Whether the key is a member's. */
    static boolean member(String visitorKey) {
        return visitorKey.startsWith(MEMBER_PREFIX);
    }

    /** Records that the visitor was seen at this time. */
    void touch(String visitorKey, Instant at);

    /** How many visitors, and members among them, were seen at or after this time. */
    Count countWithMembersSince(Instant since);

    /** Forgets visitors last seen before this time. */
    void removeBefore(Instant before);
}
