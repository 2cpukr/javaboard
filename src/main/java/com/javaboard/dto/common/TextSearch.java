package com.javaboard.dto.common;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * A list search from a {@code fragments/search-fold :: words} ({@code field}, {@code q}): where to look and the words. An
 * empty query means no search. Implementations are records that normalize the query with {@link #normalize}.
 */
public interface TextSearch {

    /** Longest query kept; the rest is cut off. */
    int MAX_LENGTH = 50;

    SearchField field();

    String query();

    /** The choices the form offers, the default first. */
    List<? extends SearchField> fields();

    /** The category the list is narrowed to (a board's list), kept by the links and the form; {@code null} for all. */
    default Long category() {
        return null;
    }

    /** Whether a board's list is narrowed to posts with a picture, kept like {@link #category}. */
    default boolean photos() {
        return false;
    }

    /** The state a list is narrowed to ({@code PostState.key}), kept like {@link #category}; {@code null} for all. */
    default String stateKey() {
        return null;
    }

    /** Whether a board's list leaves out its group of sellers ("일반판매"), kept like {@link #category}. */
    default boolean general() {
        return false;
    }

    default boolean active() {
        return !query().isEmpty();
    }

    /** The query's words, each looked for on its own. */
    default SearchWords words() {
        return SearchWords.of(query());
    }

    /**
     * The query string that keeps this search on another page of the list, e.g. {@code ?page=2&field=TITLE&q=...};
     * empty for the first page without a search, category, photo filter or state.
     */
    default String link(int page) {
        var parts = new ArrayList<String>();
        if (page > 1) {
            parts.add("page=" + page);
        }
        if (category() != null) {
            parts.add("category=" + category());
        }
        if (photos()) {
            parts.add("photos=true");
        }
        if (stateKey() != null) {
            parts.add("state=" + stateKey());
        }
        if (general()) {
            parts.add("general=true");
        }
        if (active()) {
            parts.add("field=" + field().name());
            parts.add("q=" + URLEncoder.encode(query(), StandardCharsets.UTF_8));
        }
        return parts.isEmpty() ? "" : "?" + String.join("&", parts);
    }

    /** The typed words trimmed and cut to {@value #MAX_LENGTH} characters; never {@code null}. */
    static String normalize(String query) {
        var trimmed = query == null ? "" : query.strip();
        return trimmed.length() > MAX_LENGTH ? trimmed.substring(0, MAX_LENGTH) : trimmed;
    }
}
