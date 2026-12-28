package com.javaboard.dto.board;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.CommentsClosed;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.javaboard.domain.security.AclPermission;

import java.util.Set;

/**
 * What the viewer may do on one board, for its pages' buttons and checks: {@code list} opens the post list,
 * {@code read} the posts themselves; downloading also needs reading. {@code moderate} is about one post: whoever manages
 * the board, or handles that post ({@code PostHandler}, e.g. a reported one), may read it with its
 * secret comments and make it or a comment secret or not. Deleting stays with {@code manage}.
 */
public record BoardPermissions(boolean read, boolean write, boolean reply, boolean comment, boolean manage,
                               boolean download, boolean list, @JsonIgnore boolean moderate) {

    public static BoardPermissions of(Set<AclPermission> granted) {
        return new BoardPermissions(granted.contains(AclPermission.READ), granted.contains(AclPermission.WRITE),
                granted.contains(AclPermission.REPLY), granted.contains(AclPermission.COMMENT),
                granted.contains(AclPermission.MANAGE), granted.contains(AclPermission.READ)
                        && granted.contains(AclPermission.DOWNLOAD), granted.contains(AclPermission.LIST),
                granted.contains(AclPermission.MANAGE));
    }

    /** The same without 답글, on a board whose skin has no reply posts ({@code BoardSkin.replyPosts}). */
    public BoardPermissions withoutReplies() {
        return new BoardPermissions(read, write, false, comment, manage, download, list, moderate);
    }

    /** The same on this post: nobody comments while its comments are closed ({@link CommentsClosed}). */
    public BoardPermissions on(ArticleHead article) {
        return article.getCommentsClosed() == null ? this
                : new BoardPermissions(read, write, reply, false, manage, download, list, moderate);
    }

    /** The same, for a post the viewer handles whatever the board's rules. */
    public BoardPermissions handling() {
        return new BoardPermissions(true, write, reply, comment, manage, download, list, true);
    }
}
