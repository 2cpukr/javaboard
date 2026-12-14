package com.javaboard.dto.notification;

import java.util.ArrayList;

/**
 * Which of a member's notifications a list shows: all of them, or only the unread ones ({@code ?filter=unread} on the
 * web page and the app API). Kept on the page links ({@code fragments/board :: pagination}).
 */
public enum NotificationFilter {
    ALL,
    UNREAD;

    /** {@code unread} (any case) is {@link #UNREAD}; anything else, or nothing, is {@link #ALL}. */
    public static NotificationFilter of(String value) {
        return "unread".equalsIgnoreCase(value) ? UNREAD : ALL;
    }

    /** The value in the address: {@code all} or {@code unread}. */
    public String param() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public boolean unreadOnly() {
        return this == UNREAD;
    }

    /** The query string for another page of this list, e.g. {@code ?filter=unread&page=2}; empty for page 1 of all. */
    public String link(int page) {
        var parts = new ArrayList<String>();
        if (unreadOnly()) {
            parts.add("filter=" + param());
        }
        if (page > 1) {
            parts.add("page=" + page);
        }
        return parts.isEmpty() ? "" : "?" + String.join("&", parts);
    }
}
