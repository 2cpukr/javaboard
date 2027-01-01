package com.javaboard.dto.board;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.javaboard.domain.board.CommentsClosed;
import com.javaboard.domain.board.NoticeScope;
import com.javaboard.dto.common.LinkedText;
import com.javaboard.dto.common.TextBlocks;
import com.javaboard.service.board.skin.SkinFields;

import java.util.List;

/**
 * One post as read.
 * <p>In the app's JSON a value that is empty ({@code null}, false, 0, "", an empty list) is left out, and what only the
 * web shows is not sent (docs/features/11-member-app-api.md).
 *
 * @param contentHtml the HTML of a post written with the web editor, made by the site; {@code null} for a text post
 * @param authorLevel the author's member level, {@code null} once they are gone
 * @param editedAt    when it was last changed, or {@code null} if never
 * @param editedAtOnce that change was within the minute it was written, too soon to matter to a reader (the page only)
 * @param mine     written by the viewer (who may then edit or delete it)
 * @param canReply the viewer may answer it (permission, not a notice, not too deep)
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
 * @param commentsClosed who closed its comments (nobody writes one then), {@code null} while they are open
 * @param canCloseComments the viewer may close its comments, or open them again
 * @param links what its links lead to, shown under their addresses where they stand alone on a line
 * @param confirmedAd secret as an advertisement a manager confirmed: marked "광고" instead of the lock
 */
@JsonInclude(JsonInclude.Include.NON_DEFAULT)
public record ArticleView(Long id, String title, String content, String contentHtml, String author, @JsonIgnore Integer authorLevel,
                          String writtenAt, String editedAt, @JsonIgnore boolean editedAtOnce,
                          int views, int depth, boolean notice, @JsonIgnore boolean firstPost, boolean mine, boolean canReply,
                          boolean secret, List<SkinFields.Shown> extras,
                          String authorKey, boolean authorProfile, List<LinkedText.Part> authorSignature,
                          String authorIcon, @JsonIgnore boolean authorGone, @JsonIgnore NoticeScope noticeScope,
                          @JsonIgnore String noticeStartsAt, @JsonIgnore String noticeEndsAt,
                          CommentsClosed commentsClosed, boolean canCloseComments, List<LinkBox> links,
                          boolean confirmedAd) {

    /**
     * This post for a viewer who blocked the author: named "차단한 회원", its text, skin values and the author's
     * signature replaced or left out; the title stays (lists show it anyway) (BlockedMembers).
     */
    public ArticleView blocked(String name, String text) {
        return new ArticleView(id, title, text, null, name, authorLevel, writtenAt, editedAt, editedAtOnce, views, depth, notice,
                firstPost, mine, canReply, secret, List.of(), authorKey, false, null, null, authorGone,
                noticeScope, noticeStartsAt, noticeEndsAt, commentsClosed, canCloseComments, List.of(), confirmedAd);
    }

    /** This post with its editor HTML replaced (e.g. its image addresses moved under the app's API). */
    public ArticleView withContentHtml(String html) {
        return new ArticleView(id, title, content, html, author, authorLevel, writtenAt, editedAt, editedAtOnce, views, depth, notice,
                firstPost, mine, canReply, secret, extras, authorKey, authorProfile, authorSignature,
                authorIcon, authorGone, noticeScope, noticeStartsAt, noticeEndsAt, commentsClosed, canCloseComments, links, confirmedAd);
    }

    /**
     * A text post's text as the page shows it: a program's output in a box, web addresses as links, with what they lead to.
     *
     * @param everywhere the viewer may take the summary of a link off every post ({@link LinkBox.Removal})
     */
    public List<TextBlocks.Block> blocks(boolean everywhere) {
        return LinkBoxes.in(TextBlocks.of(content), links, new LinkBox.Removal(mine, everywhere));
    }

    /** A web editor post's HTML as the page shows it, with the boxes of its links and long addresses cut short; the app gets both and draws its own. */
    public String shownHtml(boolean everywhere) {
        return LinkBoxes.shortAddresses(LinkBoxes.in(contentHtml, links, new LinkBox.Removal(mine, everywhere)));
    }
}
