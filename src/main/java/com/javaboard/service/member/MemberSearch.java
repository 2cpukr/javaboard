package com.javaboard.service.member;

import com.javaboard.domain.member.MemberStatus;

import java.util.Locale;

/**
 * What the admin member list is narrowed to: a level, a member group (its id), a status (only active or blocked: withdrawn members have their
 * own list) and a whole username, nickname or email. Each is null when not given.
 */
public record MemberSearch(Integer level, Long groupId, MemberStatus status, String text) {

    /** The longest search kept (a nickname or email is at most this long). */
    public static final int MAX_TEXT = 120;

    /** From the list's query parameters: an unknown or withdrawn status and a blank search are dropped. */
    public static MemberSearch of(Integer level, Long groupId, String status, String text) {
        MemberStatus shown = null;
        if (status != null) {
            try {
                shown = MemberStatus.valueOf(status.strip().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException unknown) {
                shown = null;
            }
        }
        if (shown == MemberStatus.WITHDRAWN) {
            shown = null;
        }
        String words = text == null || text.isBlank() ? null : text.strip();
        if (words != null && words.length() > MAX_TEXT) {
            words = words.substring(0, MAX_TEXT);
        }
        return new MemberSearch(level, groupId, shown, words);
    }

    /** Whether anything narrows the list. */
    public boolean narrowed() {
        return level != null || groupId != null || status != null || text != null;
    }
}
