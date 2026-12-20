package com.javaboard.service.common;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Counts by id from a grouped query's rows ({@code select x.id, count(...) ... group by x.id}): the first column is
 * the id, the second a number. Ids without a row are left out, so callers read them with {@code getOrDefault(id, 0L)}.
 */
public final class IdCounts {

    private IdCounts() {
    }

    /** The rows as id → count, in a map the caller may change. */
    public static Map<Long, Long> of(List<Object[]> rows) {
        Map<Long, Long> counts = new HashMap<>();
        for (var row : rows) {
            counts.put((Long) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }
}
