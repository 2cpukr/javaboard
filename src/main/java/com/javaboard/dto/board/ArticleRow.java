package com.javaboard.dto.board;

/**
 * One line of a board's list.
 *
 * @param number the number shown in the list (newest highest), or {@code null} for a notice
 * @param depth  0 for a first post, then one per reply level (indented)
 * @param fresh  still marked new ("N") by its board's {@code NewMark}
 * @param comments comments on it that are not deleted
 * @param authorLevel the author's member level, {@code null} once they are gone
 * @param recommends    its recommendations (추천)
 * @param disrecommends its not-recommendations (비추천)
 * @param secret  marked with a lock; the title is listed, the post opens only for its author and moderators
 * @param mine    written by the member looking at the list (who may change it in place on a one-line board)
 * @param authorKey the author's public id for the member menu, {@code null} when there is no member to point at
 * @param authorIcon where the author's nickname icon is shown from (instead of the name), {@code null} for none
 * @param categoryId its category, {@code null} for none; the board's list has the names ({@code CategoryView})
 * @param authorGone the author has withdrawn: {@code author} is the nickname they had, the member menu says so
 */
public record ArticleRow(Long id, Long number, String title, String author, Integer authorLevel, String date, int views, int depth,
                         boolean notice, boolean fresh, int comments, int recommends, int disrecommends,
                         boolean secret, boolean mine, String authorKey, String authorIcon,
                         boolean authorGone, Long categoryId) {

    /** This row for a viewer who blocked the author: named "차단한 회원", no icon (BlockedMembers). */
    public ArticleRow blocked(String name) {
        return new ArticleRow(id, number, title, name, authorLevel, date, views, depth, notice, fresh, comments,
                recommends, disrecommends, secret, mine, authorKey, null, authorGone, categoryId);
    }
}
