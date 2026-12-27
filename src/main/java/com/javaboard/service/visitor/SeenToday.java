package com.javaboard.service.visitor;

import java.time.LocalDate;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keys this server already counted today (daily visitors, searches per person), so a repeat writes nothing. Starts
 * empty on a new day; past {@code limit} keys it stops remembering and later requests are counted again (the tables'
 * own rules, such as a unique key, still decide).
 */
public final class SeenToday {

    private final int limit;
    private volatile Day day = new Day(LocalDate.MIN, ConcurrentHashMap.newKeySet());

    private record Day(LocalDate date, Set<String> keys) {
    }

    public SeenToday(int limit) {
        this.limit = limit;
    }

    public boolean contains(LocalDate today, String key) {
        return current(today).keys().contains(key);
    }

    public void remember(LocalDate today, String key) {
        var keys = current(today).keys();
        if (keys.size() < limit) {
            keys.add(key);
        }
    }

    /**
     * Takes the key for whoever asks first, so that several requests at once count it once; true past the limit too.
     * Give it back with {@link #forget} when counting fails.
     */
    public boolean take(LocalDate today, String key) {
        var keys = current(today).keys();
        return keys.size() < limit ? keys.add(key) : !keys.contains(key);
    }

    public void forget(LocalDate today, String key) {
        current(today).keys().remove(key);
    }

    private Day current(LocalDate today) {
        var current = day;
        if (!current.date().equals(today)) {
            current = new Day(today, ConcurrentHashMap.newKeySet());
            day = current;
        }
        return current;
    }
}
