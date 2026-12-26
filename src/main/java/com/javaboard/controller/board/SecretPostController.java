package com.javaboard.controller.board;

import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.SecretPostException;
import com.javaboard.service.post.PostReader;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Asked when a secret post's title is pressed in a list ({@code /boards/free/12?refusal}, site-ui/common.js): why it would
 * not open for this reader, so that they stay on the list and are told there. Nothing (204) when it opens, or when its
 * own page has more to say (sign in first, deleted, moved). The lists are the same for everyone, so they cannot tell.
 * Asking opens nothing: no view, no points.
 */
@RestController
@Hidden
public class SecretPostController {

    public record Refusal(String message) {
    }

    private final BoardAccess access;
    private final PostReader posts;

    public SecretPostController(BoardAccess access, PostReader posts) {
        this.access = access;
        this.posts = posts;
    }

    @GetMapping(path = "/boards/{code}/{id}", params = "refusal")
    public ResponseEntity<Refusal> refusal(@PathVariable String code, @PathVariable Long id,
                                           @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                           Authentication authentication) {
        try {
            var board = access.open(code);
            posts.requireReadable(board, id, BoardPages.userId(principal), access.permissions(authentication, board, id));
        } catch (SecretPostException secret) {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Refusal(secret.getMessage()));
        } catch (BusinessException other) {
            // The post's own page says it.
        }
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
