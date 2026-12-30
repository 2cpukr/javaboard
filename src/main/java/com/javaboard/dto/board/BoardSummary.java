package com.javaboard.dto.board;

import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.board.SecretMode;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardVoting;
import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * What a board's pages show about the board itself.
 *
 * @param reports members may report its posts and comments
 * @param findsAds an AI reports its posts that look like advertisements; only for the web's link to them
 * @param polls   authors may add a poll to their posts
 * @param giveaways authors may add a giveaway (추첨) to their posts
 * @param listUnderPost a post's page shows the board's list under it
 * @param commentPhotos new comments may carry a photo
 * @param commentVideos new comments may carry a video link
 * @param secretCommentsShared a new secret comment is also for the post's author and whoever a reply answers
 * @param secretPostsShared a post its author makes secret stays open to who commented on it
 * @param originalView pictures open as they were uploaded for those who may download ("원본 보기 허용"); only for the web's
 *                     comment photos
 * @param fileMaxBytes the board's own limit of one file, a comment's photo too (the site's is {@code AttachmentLimits});
 *                     only for the web's comment form
 */
public record BoardSummary(Long id, String code, String name, String description, Long groupId, String groupName,
                           BoardVoting voting, boolean reports, boolean polls, SecretMode secretMode,
                           ListScope listScope, boolean giveaways, boolean listUnderPost,
                           boolean commentPhotos, boolean commentVideos, boolean secretCommentsShared, boolean secretPostsShared, @JsonIgnore boolean originalView,
                           @JsonIgnore long fileMaxBytes, @JsonIgnore boolean findsAds) {

    /** Its managers have a list of reports: members' or the AI's. */
    @JsonIgnore
    public boolean reportList() {
        return reports || findsAds;
    }

    /** New comments may carry a photo or a video link: the comment form is sent as a file upload. */
    public boolean commentMedia() {
        return commentPhotos || commentVideos;
    }

    /** Needs the board's group loaded. */
    public static BoardSummary of(Board board) {
        return new BoardSummary(board.getId(), board.getCode(), board.getName(), board.getDescription(),
                board.getGroup().getId(), board.getGroup().getName(), board.getVoting(),
                board.isReportable(), board.allowsPolls(), board.getSecretMode(), board.getListScope(),
                board.allowsGiveaways(), board.listsUnderPost(), board.allowsCommentPhotos(), board.allowsCommentVideos(),
                board.sharesSecretComments(), board.sharesSecretPosts(),
                board.getAttachments().originalView(), board.getAttachments().maxBytes(), board.findsAds());
    }
}
