package com.javaboard.dto.board;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * One line of a board's list.
 * <p>In the app's JSON a value that is empty ({@code null}, false, 0, "", an empty list) is left out, and what only the
 * web shows is not sent (docs/features/11-member-app-api.md).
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
 * @param confirmedAd secret as an advertisement a manager confirmed: marked "광고" instead of the lock, its title struck through
 * @param authorGone the author has withdrawn: {@code author} is the nickname they had, the member menu says so
 */
@JsonInclude(JsonInclude.Include.NON_DEFAULT)
public record ArticleRow(Long id, @JsonIgnore Long number, String title, String author, @JsonIgnore Integer authorLevel, String date, int views, int depth,
                         boolean notice, boolean fresh, int comments, int recommends, int disrecommends,
                         boolean secret, boolean mine, String authorKey, String authorIcon,
                         @JsonIgnore boolean authorGone, Long categoryId, boolean confirmedAd) {

    /** This row for the member who wrote it. */
    public ArticleRow own() {
        return new ArticleRow(id, number, title, author, authorLevel, date, views, depth, notice, fresh, comments,
                recommends, disrecommends, secret, true, authorKey, authorIcon, authorGone, categoryId, confirmedAd);
    }

    /** This row for a viewer who blocked the author: named "차단한 회원", no icon (BlockedMembers). */
    public ArticleRow blocked(String name) {
        return new ArticleRow(id, number, title, name, authorLevel, date, views, depth, notice, fresh, comments,
                recommends, disrecommends, secret, mine, authorKey, null, authorGone, categoryId, confirmedAd);
    }
}
