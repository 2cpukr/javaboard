package com.javaboard.controller.board;

import com.javaboard.service.board.BoardAccess;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Asked when 글쓰기, 답글 or 끌어 올리기 is pressed (links marked data-write-link, site-ui/common.js): why the member may not
 * write a post yet, so that they stay where they are and are told there. Nothing (204) when the form opens or has
 * something else to say itself. Asked on the press, so that lists and posts are read without counting anything.
 */
@RestController
@Hidden
public class WriteRefusalController {

    /** Why, and from when they may: two lines of the box beside the button. */
    public record Refusal(String reason, String then) {
    }

    private final BoardAccess access;
    private final WriteWaits waits;

    public WriteRefusalController(BoardAccess access, WriteWaits waits) {
        this.access = access;
        this.waits = waits;
    }

    @GetMapping(path = {"/boards/{code}/write", "/boards/{code}/{id}/reply", "/boards/{code}/{id}/relist"}, params = "refusal")
    public ResponseEntity<Refusal> refusal(@PathVariable String code, Authentication authentication) {
        var wait = waits.post(access.permissions(authentication, access.open(code)));
        return wait == null ? ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build()
                : ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Refusal(wait.reason(), wait.then()));
    }
}
