package com.javaboard.dto.point;

/**
 * What the admin point history is narrowed to.
 *
 * @param name     the nickname or username typed ({@code ""} = none)
 * @param linked   the masked username of the member a link names by id, {@code null} when none does
 * @param userId   the member asked for either way, or {@code null} (everyone, or no one member has that name)
 * @param balance  that member's points, or {@code null}
 * @param boardId  one board, or {@code null}
 * @param problem  why the name typed is not one member, or {@code null}
 */
public record PointFilter(String name, String linked, Long userId, Long balance, Long boardId, String problem) {

    /** A name was typed that is not one member: the list is empty. */
    public boolean unknown() {
        return problem != null;
    }
}
