package com.javaboard.dto.board;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.javaboard.dto.common.TextBlocks;

import java.util.List;

/**
 * One comment under a post, in display order.
 * <p>In the app's JSON a value that is empty ({@code null}, false, 0, "", an empty list) is left out, and what only the
 * web shows is not sent (docs/features/11-member-app-api.md).
 *
 * @param reply     a reply to the comment above it (indented)
 * @param deleted   deleted while it has replies: shown as "삭제된 댓글입니다." without author or text
 * @param authorLevel the author's member level, {@code null} once they are gone (or deleted)
 * @param writtenAt {@code yyyy-MM-dd HH:mm} today, {@code yyyy-MM-dd} from the next day on
 * @param fresh     still marked new ("N") by its board's {@code NewMark}
 * @param edited    changed after it was written
 * @param mine      written by the viewer (who may edit it)
 * @param canReply  the viewer may reply to it
 * @param canDelete the viewer may delete it (its author or a board manager)
 * @param secret    a secret comment (비밀 댓글)
 * @param hidden    secret and not the viewer's to see: shown as "비밀글입니다." without text or actions
 * @param authorKey the author's public id for the member menu, {@code null} when there is no member to point at
 * @param authorProfile the author shows a profile: the member menu offers "프로필 보기"
 * @param authorIcon where the author's nickname icon is shown from (instead of the name), {@code null} for none
 * @param authorGone the author has withdrawn: {@code author} is the nickname they had, the member menu says so
 * @param repliesFull its comment (this one, or its parent for a reply) has as many replies as one may have
 *                    (site setting comment.max_replies): no reply button, a new comment instead
 * @param mention   a reply's leading "@닉네임" naming someone in its thread (the 답글 form fills it in), shown apart;
 *                  {@code null} for none. {@code content} still starts with it.
 * @param imageId   its photo, shown from the post's comment photo address; {@code null} for none (or not the viewer's
 *                  to see)
 * @param photo     how large that photo is shown on the web, {@code null} for none
 * @param video     its video link, {@code null} for none (or not the viewer's to see)
 * @param note      the site's note on a copied or moved post, not an answer to choose
 * @param byWriter  written by the post's own author: a dot after the name (never for one the viewer blocked)
 * @param siteRules what the site's own writer of it (the comment bot, {@code SiteCommentWriter}) tells about itself when
 *                  its name is pressed; {@code null} for a member's comment
 * @param heldAd    for its author: the site's AI took it for an advertisement and closed it ({@code CLOSED}; {@code OBJECTED}
 *                  once they said it is none, {@code CONFIRMED} once a manager left it so); {@code null} otherwise
 * @param reportedAd for its author: the site's AI reported it as an advertisement (closed or not), so they can neither edit nor
 *                   delete it
 */
@JsonInclude(JsonInclude.Include.NON_DEFAULT)
public record CommentView(Long id, boolean reply, boolean deleted, String author, @JsonIgnore Integer authorLevel, String writtenAt, boolean fresh, boolean edited,
                          String content, boolean mine, boolean canReply, boolean canDelete, boolean secret, boolean hidden,
                          String authorKey, boolean authorProfile, String authorIcon, @JsonIgnore boolean authorGone,
                          @JsonIgnore boolean repliesFull, @JsonIgnore String mention, Long imageId, @JsonIgnore CommentPhoto photo, VideoLink video, boolean note,
                          boolean byWriter, List<String> siteRules, String heldAd, boolean reportedAd) {

    /**
     * This comment for a viewer who blocked the author: named "차단한 회원", its text replaced and its photo or video
     * left out (BlockedMembers).
     */
    public CommentView blocked(String name, String text) {
        return new CommentView(id, reply, deleted, name, authorLevel, writtenAt, fresh, edited, hidden ? content : text,
                mine, canReply, canDelete, secret, hidden, authorKey, false, null, authorGone, repliesFull, hidden ? mention : null,
                null, null, null, note, false, siteRules, heldAd, reportedAd);
    }

    /** Written by the site itself, not a member: no member menu, and nothing to report. */
    @JsonIgnore
    public boolean isBySite() {
        return siteRules != null;
    }

    /** The text after the leading "@닉네임" ({@link #mention()}), or the whole text. */
    public String afterMention() {
        return mention == null || content == null ? content : content.substring(mention.length());
    }

    /** {@link #afterMention()} as the page shows it: a program's output in a box, web addresses as links. */
    public List<TextBlocks.Block> blocks() {
        var blocks = TextBlocks.of(afterMention());
        // Output right after "@닉네임 ": its first line stays in line with the others without that space.
        return mention != null && !blocks.isEmpty() && blocks.getFirst().columns()
                ? TextBlocks.of(afterMention().substring(1)) : blocks;
    }
}
