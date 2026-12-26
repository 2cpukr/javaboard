package com.javaboard.service.ratelimit;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * How often each of a few values came ({@code rate_limit_logs.user_agents}, {@code paths}): the first {@code max}
 * different ones, stored one per line as the count, a tab and the value. The values have no control characters
 * ({@link RequestSender}).
 */
final class RequestTally {

    private final int max;
    private final Map<String, Long> counts = new LinkedHashMap<>();

    RequestTally(int max) {
        this.max = max;
    }

    /** Counts {@code value} once more; true when it is new. */
    boolean add(String value) {
        if (value.isEmpty()) {
            return false;
        }
        var before = counts.get(value);
        if (before == null && counts.size() >= max) {
            return false;
        }
        counts.merge(value, 1L, Long::sum);
        return before == null;
    }

    /** As stored; {@code null} for none. */
    String text() {
        return counts.isEmpty() ? null : counts.entrySet().stream().map(entry -> entry.getValue() + "\t" + entry.getKey())
                .collect(Collectors.joining("\n"));
    }

    /** The values of a stored text with their counts; none for {@code null}. */
    static Map<String, Long> parse(String text) {
        var counts = new LinkedHashMap<String, Long>();
        if (text != null) {
            text.lines().map(line -> line.split("\t", 2)).filter(parts -> parts.length == 2 && parts[0].matches("\\d{1,18}"))
                    .forEach(parts -> counts.merge(parts[1], Long.parseLong(parts[0]), Long::sum));
        }
        return counts;
    }
}
