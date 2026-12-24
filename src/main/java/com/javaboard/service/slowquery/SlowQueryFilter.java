package com.javaboard.service.slowquery;

import com.javaboard.service.slowquery.SlowQueryQueryService.View;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;

/**
 * What the slow query records are narrowed to: a {@link View}, whole days in the service time zone (either end may be
 * null, both included) and words of where they ran ({@code origin}: "search" finds {@code GET /search}).
 */
public record SlowQueryFilter(View view, LocalDate from, LocalDate to, String origin) {

    /** Longest text looked for; the rest is cut off. */
    public static final int MAX_LENGTH = 100;

    public SlowQueryFilter {
        if (from != null && to != null && from.isAfter(to)) {
            var swap = from;
            from = to;
            to = swap;
        }
        origin = origin == null ? "" : origin.strip();
        if (origin.length() > MAX_LENGTH) {
            origin = origin.substring(0, MAX_LENGTH);
        }
    }

    /** Whether nothing is looked for: no days and no place, whatever the view. */
    public boolean isEmpty() {
        return from == null && to == null && origin.isEmpty();
    }

    /** The screen's address keeping this filter in this view, for the page links. */
    public String link() {
        return link(view);
    }

    /** The screen's address keeping what is looked for in another view, for the tabs. */
    public String link(View view) {
        var parts = new ArrayList<String>();
        if (view != View.ALL) {
            parts.add("view=" + view.param());
        }
        if (from != null) {
            parts.add("from=" + from);
        }
        if (to != null) {
            parts.add("to=" + to);
        }
        if (!origin.isEmpty()) {
            parts.add("origin=" + URLEncoder.encode(origin, StandardCharsets.UTF_8));
        }
        return SlowQueryQueryService.PATH + (parts.isEmpty() ? "" : "?" + String.join("&", parts));
    }

    /** The view with nothing looked for. */
    public String cleared() {
        return new SlowQueryFilter(view, null, null, null).link();
    }
}
