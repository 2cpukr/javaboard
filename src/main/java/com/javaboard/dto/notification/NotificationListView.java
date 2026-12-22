package com.javaboard.dto.notification;

import com.javaboard.dto.common.PageNavigation;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * One page of a member's notifications, newest first, with the totals: {@code total} is all of them and
 * {@code unread} the unread ones whichever {@code filter} (all or unread) chose the page.
 */
public record NotificationListView(List<NotificationView> items, PageNavigation nav, long total, long unread,
                                   String filter) {

    /** The page, 1 first: the same name as the app's other lists. */
    @JsonProperty
    public int page() {
        return nav.current();
    }

    @JsonProperty
    public int totalPages() {
        return nav.total();
    }
}
