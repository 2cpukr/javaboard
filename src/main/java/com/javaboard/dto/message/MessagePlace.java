package com.javaboard.dto.message;

/**
 * The place in a box a message was opened from: its page and search, and the box itself when it was the kept one
 * (otherwise the box the message is in). Links and forms carry it, so "목록", removing or keeping messages and giving
 * up an answer lead back to where the member was.
 */
public record MessagePlace(String box, Integer page, MessageSearch.Field field, String q) {

    /** The place a list page shows, for the messages and forms on it. */
    public static MessagePlace of(MessagePage shown) {
        return new MessagePlace(shown.box().path(), shown.nav().current(), shown.search().field(),
                shown.search().query());
    }

    public int pageNumber() {
        return page == null ? 1 : page;
    }

    public MessageSearch search() {
        return new MessageSearch(field, q);
    }

    /** The box to go back to from a message in {@code own}. */
    public MessageBox boxFrom(MessageBox own) {
        return fromKept() ? MessageBox.KEPT : own;
    }

    /** What the box's address takes to show this page and search, e.g. {@code ?page=2&field=TITLE&q=...}. */
    public String listQuery() {
        return search().link(pageNumber());
    }

    /** What a message's address takes to lead back here: {@link #listQuery}, with the kept box named. */
    public String messageQuery() {
        var query = listQuery();
        return fromKept() ? (query.isEmpty() ? "?" : query + "&") + "box=" + MessageBox.KEPT.path() : query;
    }

    private boolean fromKept() {
        return MessageBox.KEPT.path().equals(box);
    }
}
