package com.javaboard.dto.board;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;

/**
 * What the list of posts or comments written by AI apps is narrowed to: comments instead of posts, one app (its first
 * registration's id), one board, a member by whole nickname or username, and days in the service time zone (both
 * included). Nothing set shows every post.
 */
public record AiWrittenFilter(boolean comments, Long app, Long board, String member, LocalDate from, LocalDate to) {

    /** The {@code type} of the comments' list; anything else shows the posts. */
    public static final String COMMENTS = "comments";
    public static final String ARTICLES = "articles";
    static final int MAX_MEMBER = 100;

    public AiWrittenFilter {
        member = member == null ? "" : member.strip();
        if (member.length() > MAX_MEMBER) {
            member = member.substring(0, MAX_MEMBER);
        }
        if (from != null && to != null && from.isAfter(to)) {
            var swap = from;
            from = to;
            to = swap;
        }
    }

    public String type() {
        return comments ? COMMENTS : ARTICLES;
    }

    /** Whether it asks for less than everything: without that, all of it is not deleted at once. */
    public boolean narrowed() {
        return app != null || board != null || !member.isEmpty() || from != null || to != null;
    }

    /** What is listed, as the screen calls it. */
    public String label() {
        return comments ? "댓글" : "글";
    }

    /** The screen's address keeping this filter, for the page links. */
    public String link(String path) {
        var parts = new ArrayList<String>();
        parts.add("type=" + type());
        if (app != null) {
            parts.add("app=" + app);
        }
        if (board != null) {
            parts.add("board=" + board);
        }
        if (!member.isEmpty()) {
            parts.add("member=" + URLEncoder.encode(member, StandardCharsets.UTF_8));
        }
        if (from != null) {
            parts.add("from=" + from);
        }
        if (to != null) {
            parts.add("to=" + to);
        }
        return path + "?" + String.join("&", parts);
    }
}
