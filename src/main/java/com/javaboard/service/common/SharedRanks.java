package com.javaboard.service.common;

import java.util.ArrayList;
import java.util.List;

/** The places of a ranking from its rows (member id, score), highest first; the same score shares a place (1, 2, 2, 4). */
public final class SharedRanks {

    /** Makes one place. */
    @FunctionalInterface
    public interface Place<T> {
        T of(int rank, Long userId, long score);
    }

    private SharedRanks() {
    }

    /** The places up to {@code last} (ties at the last place included). */
    public static <T> List<T> of(List<Object[]> rows, int last, Place<T> place) {
        var places = new ArrayList<T>();
        int rank = 0;
        long previous = Long.MIN_VALUE;
        for (int i = 0; i < rows.size(); i++) {
            long score = ((Number) rows.get(i)[1]).longValue();
            if (score != previous) {
                rank = i + 1;
                previous = score;
            }
            if (rank > last) {
                break;
            }
            places.add(place.of(rank, (Long) rows.get(i)[0], score));
        }
        return places;
    }
}
