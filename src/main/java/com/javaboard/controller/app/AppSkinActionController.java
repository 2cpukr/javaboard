package com.javaboard.controller.app;

import com.javaboard.dto.app.AppCreated;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.jobs.JobPostings;
import com.javaboard.service.board.skin.OneLinePosts;
import com.javaboard.service.market.MarketStatus;
import com.javaboard.service.market.MarketTrades;
import com.javaboard.service.qna.QnaAnswerService;
import com.javaboard.service.request.RequestKeys;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * What board skins let members do, in the app with the web's rules: choosing a Q&A answer, switching a 중고장터 trade's
 * status, closing a 구인 post, and writing or changing a line on a 한줄 board. Each board answers only its own skin's
 * action (404 otherwise).
 */
@RestController
@RequestMapping(value = "/api/v1/boards/{code}", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Board skins", description = "회원 앱: 질문답변 채택, 중고장터 상태, 구인 마감, 한줄 게시판")
public class AppSkinActionController {

    @Schema(description = "채택할 댓글")
    public record AnswerRequest(Long commentId) {
    }

    @Schema(description = "거래 상태")
    public record MarketStatusRequest(MarketStatus status) {
    }

    @Schema(description = "한 줄")
    public record LineRequest(String text) {
    }

    private final BoardAccess access;
    private final QnaAnswerService answers;
    private final MarketTrades trades;
    private final JobPostings jobs;
    private final OneLinePosts lines;
    private final ArticleService articles;
    private final RequestKeys once;

    public AppSkinActionController(BoardAccess access, QnaAnswerService answers, MarketTrades trades, JobPostings jobs,
                                   OneLinePosts lines, ArticleService articles, RequestKeys once) {
        this.once = once;
        this.access = access;
        this.answers = answers;
        this.trades = trades;
        this.jobs = jobs;
        this.lines = lines;
        this.articles = articles;
    }

    @PostMapping(value = "/articles/{id}/answer", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "질문답변: 답변 채택", description = "질문을 쓴 회원이 댓글 하나를 채택(웹의 채택 버튼과 같은 규칙, 거부는 409와 문구)")
    public void answer(@PathVariable String code, @PathVariable Long id, @RequestBody AnswerRequest request,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        if (request.commentId() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "채택할 댓글을 고르세요.");
        }
        answers.choose(board, id, request.commentId(), principal.getUserId());
    }

    @PutMapping(value = "/articles/{id}/market-status", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "중고장터: 거래 상태 바꾸기", description = "글쓴이나 게시판 관리자가 status를 바꿈(웹의 상태 버튼과 같은 규칙)")
    public void marketStatus(@PathVariable String code, @PathVariable Long id, @RequestBody MarketStatusRequest request,
                             @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        if (request.status() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "거래 상태를 고르세요.");
        }
        trades.change(board, id, principal.getUserId(), access.permissions(authentication, board).manage(),
                request.status());
    }

    @PostMapping("/articles/{id}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "구인: 공고 마감", description = "글쓴이나 게시판 관리자가 마감(이미 마감·기간 만료면 409)")
    public void close(@PathVariable String code, @PathVariable Long id,
                      @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        jobs.close(board, id, principal.getUserId(), access.permissions(authentication, board).manage());
    }

    @PostMapping(value = "/lines", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "한줄 게시판: 한 줄 쓰기", description = "text 한 줄이 글 제목이자 본문(웹 목록의 입력 칸과 같은 규칙, 거부는 409와 문구). "
            + "한줄 스킨이 아닌 게시판은 404. 지우기는 글 지우기(DELETE .../articles/{id})." + RequestKeys.DOCS)
    public AppCreated writeLine(@PathVariable String code, @RequestBody LineRequest request,
                                @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                                @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = lines.lineBoard(access.open(code));
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.write(), "이 게시판에 글을 쓸 권한이 없습니다.");
        var form = lines.form(request.text());
        return once.once(principal.getUserId(), key, "article:" + board.getCode(), AppCreated.class, () ->
                new AppCreated(articles.write(board, principal.getUserId(), form, permissions)));
    }

    @PutMapping(value = "/lines/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "한줄 게시판: 내 줄 고치기")
    public void editLine(@PathVariable String code, @PathVariable Long id, @RequestBody LineRequest request,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = lines.lineBoard(access.openReadable(code, authentication));
        articles.edit(board, id, principal.getUserId(), lines.form(request.text()),
                access.permissions(authentication, board));
    }
}
