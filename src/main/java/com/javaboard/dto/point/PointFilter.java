package com.javaboard.dto.point;

import java.time.LocalDate;

/**
 * What the admin point history is narrowed to.
 *
 * @param nickname the nickname typed ({@code ""} = none)
 * @param linked   the masked nickname (or username without one) of the member a link names by id, {@code null} when none does
 * @param userId   the member asked for either way, or {@code null} (everyone, or nobody has that nickname)
 * @param balance  that member's points, or {@code null}
 * @param boardId  one board, or {@code null}
 * @param from     the first day in the service time zone, or {@code null}
 * @param to       the last day (included), or {@code null}; swapped ends are put in order
 */
public record PointFilter(String nickname, String linked, Long userId, Long balance, Long boardId,
                          LocalDate from, LocalDate to) {

    public PointFilter {
        if (from != null && to != null && from.isAfter(to)) {
            var swap = from;
            from = to;
            to = swap;
        }
    }

    /** A nickname was asked for and nobody has it: the list is empty. */
    public boolean unknown() {
        return !nickname.isEmpty() && userId == null;
    }
}
