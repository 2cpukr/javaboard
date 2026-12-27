package com.javaboard.controller.app.board;

import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.jobs.JobPostings;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Closing a 구인 post in the app, with the web's rules (JobController).
 * Boards of other skins answer 404.
 */
@RestController
@RequestMapping(value = "/api/v1/boards/{code}", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Board skins", description = "회원 앱: 구인 마감")
public class AppJobController {

    private final BoardAccess access;
    private final JobPostings jobs;

    public AppJobController(BoardAccess access, JobPostings jobs) {
        this.access = access;
        this.jobs = jobs;
    }

    @PostMapping("/articles/{id}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "구인: 공고 마감", description = "글쓴이나 게시판 관리자가 마감(이미 마감·기간 만료면 409)")
    public void close(@PathVariable String code, @PathVariable Long id,
                      @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        jobs.close(board, id, principal.getUserId(), access.permissions(authentication, board).manage());
    }
}
