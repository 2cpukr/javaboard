package com.javaboard.controller.board;

import com.javaboard.dto.board.LinkDetailView;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.linksummary.LinkDetails;
import com.javaboard.service.post.PostReader;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * What follows the summary of a link to a page in another language when it is opened, on the web (site-ui/link-box.js) and in the app: for everyone who may read
 * the post, visitors too.
 */
@RestController
public class LinkDetailController {

    private final BoardAccess access;
    private final PostReader posts;
    private final LinkDetails details;

    public LinkDetailController(BoardAccess access, PostReader posts, LinkDetails details) {
        this.access = access;
        this.posts = posts;
        this.details = details;
    }

    @GetMapping(value = {"/boards/{code}/{id}/link-detail", "/api/v1/boards/{code}/articles/{id}/link-detail"},
            produces = MediaType.APPLICATION_JSON_VALUE)
    public LinkDetailView detail(@PathVariable String code, @PathVariable Long id, @RequestParam String address,
                                 @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        posts.requireReadable(board, id, BoardPages.userId(principal), access.permissions(authentication, board, id));
        return details.of(board, id, address);
    }
}
