package com.javaboard.dto.board;

import com.javaboard.domain.board.NoticeScope;
import com.javaboard.dto.common.LinkedText;
import com.javaboard.service.board.skin.SkinFields;

import java.util.List;

/**
 * One post as read.
 *
 * @param contentHtml the HTML of a post written with the web editor, made by the site; {@code null} for a text post
 * @param authorLevel the author's member level, {@code null} once they are gone
 * @param editedAt    when it was last changed, or {@code null} if never
 * @param mine     written by the viewer (who may then edit or delete it)
 * @param canReply the viewer may answer it (permission, not a notice, not too deep)
 * @param previous the post before it in the board's list, or {@code null}
 * @param next     the post after it in the board's list, or {@code null}
 * @param secret   seen only by its author, administrators and board managers
 * @param extras   the values its board skin keeps (label and shown value), only those set
 * @param authorKey the author's public id for the member menu, {@code null} when there is no member to point at
 * @param authorProfile the author shows a profile: the member menu offers "프로필 보기"
 * @param authorSignature the author's signature shown under the post (addresses as links), {@code null} when none
 * @param authorIcon where the author's nickname icon is shown from (instead of the name), {@code null} for none
 * @param authorGone the author has withdrawn: {@code author} is the nickname they had, the member menu says so
 * @param noticeScope   shown on other boards too (그룹·전체 공지), or {@code null}
 * @param noticeStartsAt that notice's start, as a datetime-local value in the service time zone ("" for at once)
 * @param noticeEndsAt   that notice's end, the same way ("" for no end)
 */
public record ArticleView(Long id, String title, String content, String contentHtml, String author, Integer authorLevel,
                          String writtenAt, String editedAt,
                          int views, int depth, boolean notice, boolean firstPost, boolean mine, boolean canReply,
                          Neighbour previous, Neighbour next, boolean secret, List<SkinFields.Shown> extras,
                          String authorKey, boolean authorProfile, List<LinkedText.Part> authorSignature,
                          String authorIcon, boolean authorGone, NoticeScope noticeScope,
                          String noticeStartsAt, String noticeEndsAt) {

    /**
     * This post for a viewer who blocked the author: named "차단한 회원", its text, skin values and the author's
     * signature replaced or left out; the title stays (lists show it anyway) (BlockedMembers).
     */
    public ArticleView blocked(String name, String text) {
        return new ArticleView(id, title, text, null, name, authorLevel, writtenAt, editedAt, views, depth, notice,
                firstPost, mine, canReply, previous, next, secret, List.of(), authorKey, false, null, null, authorGone,
                noticeScope, noticeStartsAt, noticeEndsAt);
    }

    /** This post with its editor HTML replaced (e.g. its image addresses moved under the app's API). */
    public ArticleView withContentHtml(String html) {
        return new ArticleView(id, title, content, html, author, authorLevel, writtenAt, editedAt, views, depth, notice,
                firstPost, mine, canReply, previous, next, secret, extras, authorKey, authorProfile, authorSignature,
                authorIcon, authorGone, noticeScope, noticeStartsAt, noticeEndsAt);
    }

    /** A text post's text cut at its web addresses, which the page shows as links. */
    public List<LinkedText.Part> linkedText() {
        return LinkedText.of(content);
    }

    public record Neighbour(Long id, String title) {
    }
}
