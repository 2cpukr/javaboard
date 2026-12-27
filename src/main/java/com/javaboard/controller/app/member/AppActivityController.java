package com.javaboard.controller.app.member;

import com.javaboard.dto.app.AppActivityPage;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleScrapService;
import com.javaboard.service.board.MyBoardActivityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The member's own posts, comments and scraps in the app, as the web's member pages (/my/articles, /my/comments,
 * /my/scraps), on the boards the member may read now.
 */
@RestController
@RequestMapping(value = "/api/v1/me", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - My activity", description = "회원 앱: 내 글·댓글, 스크랩")
public class AppActivityController {

    private final MyBoardActivityService activity;
    private final ArticleScrapService scraps;

    public AppActivityController(MyBoardActivityService activity, ArticleScrapService scraps) {
        this.activity = activity;
        this.scraps = scraps;
    }

    @GetMapping("/articles")
    @Operation(summary = "내 글", description = "board: 게시판 id(없으면 전체), state: 그 게시판 글의 상태(응답 states의 key, 중고장터)")
    public AppActivityPage articles(@RequestParam(required = false) Long board,
                                    @RequestParam(required = false) String state, @RequestParam(defaultValue = "1") int page,
                                    @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return AppActivityPage.of(activity.articles(authentication, principal.getUserId(), board, state, page));
    }

    @GetMapping("/comments")
    @Operation(summary = "내 댓글")
    public AppActivityPage comments(@RequestParam(required = false) Long board, @RequestParam(defaultValue = "1") int page,
                                    @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return AppActivityPage.of(activity.comments(authentication, principal.getUserId(), board, page));
    }

    @GetMapping("/scraps")
    @Operation(summary = "스크랩 목록", description = "board: 게시판 id(없으면 전체), q: 글 제목 검색(띄어 쓴 낱말이 모두 든 제목, "
            + "50자까지; 게시판별 수도 검색 결과 기준)")
    public AppActivityPage scraps(@RequestParam(required = false) Long board, @RequestParam(required = false) String q,
                                  @RequestParam(defaultValue = "1") int page,
                                  @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return AppActivityPage.of(activity.scraps(authentication, principal.getUserId(), board, q, page));
    }

    @DeleteMapping("/scraps/{scrapId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "스크랩 지우기", description = "목록의 scrapId")
    public void deleteScrap(@PathVariable Long scrapId, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        scraps.remove(scrapId, principal.getUserId());
    }
}
