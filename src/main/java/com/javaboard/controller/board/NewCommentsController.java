package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.comment.CommentQueryService;
import com.javaboard.service.post.PostReader;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * "새 댓글 3" at the head of a post ({@code /boards/free/12?after=34}): on to the first comment someone else wrote after
 * the last one the reader had seen. Which one that is only their browser knows (site-ui/read-posts.js); it asks here when
 * the first new comment is on another comment page. Only for those who may read the post, like the post itself.
 */
@SitePage
public class NewCommentsController {

    private final BoardAccess access;
    private final PostReader posts;
    private final CommentQueryService comments;

    public NewCommentsController(BoardAccess access, PostReader posts, CommentQueryService comments) {
        this.access = access;
        this.posts = posts;
        this.comments = comments;
    }

    @GetMapping(path = "/boards/{code}/{id}", params = "after")
    public String first(@PathVariable String code, @PathVariable Long id, @RequestParam long after,
                        @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.open(code);
        var viewerId = BoardPages.userId(principal);
        posts.requireReadable(board, id, viewerId, access.permissions(authentication, board, id));
        return "redirect:" + comments.firstAfter(board, id, after, viewerId)
                .map(comment -> PostLinks.comment(board.getCode(), id, comment))
                .orElseGet(() -> BoardPages.postPath(board.getCode(), id) + "#comments");
    }
}
