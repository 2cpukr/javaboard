package com.javaboard.controller.app.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.VoteType;
import com.javaboard.dto.app.AppDone;
import com.javaboard.dto.board.ArticleVotes;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleScrapService;
import com.javaboard.service.board.ArticleVoteService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.comment.CommentClosing;
import com.javaboard.service.linksummary.RemovedLinkSummaries;
import com.javaboard.service.report.AiHeldComments;
import com.javaboard.service.report.AiHeldPosts;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import com.javaboard.dto.board.SecretRequest;
import com.javaboard.service.board.OwnPosts;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.function.BiFunction;

/**
 * A post's recommend buttons, scrap and 댓글 닫기 in the app, under the web's rules ({@link ArticleVoteService},
 * {@link ArticleScrapService}): the board must use them, members only, no votes on one's own post, one vote each.
 */
@RestController
@RequestMapping(value = "/api/v1/boards/{code}/articles/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Posts", description = "회원 앱: 추천, 스크랩, 편집기 이미지")
public class AppArticleActionController {

    private final BoardAccess access;
    private final ArticleVoteService votes;
    private final ArticleScrapService scraps;
    private final OwnPosts ownPosts;
    private final CommentClosing closing;
    private final RemovedLinkSummaries linkSummaries;
    private final AiHeldPosts held;
    private final AiHeldComments heldComments;

    public AppArticleActionController(BoardAccess access, ArticleVoteService votes, ArticleScrapService scraps,
                                     OwnPosts ownPosts, CommentClosing closing, RemovedLinkSummaries linkSummaries,
                                     AiHeldPosts held, AiHeldComments heldComments) {
        this.heldComments = heldComments;
        this.held = held;
        this.linkSummaries = linkSummaries;
        this.ownPosts = ownPosts;
        this.closing = closing;
        this.access = access;
        this.votes = votes;
        this.scraps = scraps;
    }

    @PutMapping(value = "/secret", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "비밀글로 바꾸기·해제", description = "글쓴이(작성자가 고르는 게시판). 수정이 아니라서 댓글이 달려 수정할 수 없는 글도 됨. "
            + "물을 말은 글 보기의 own.secretAsk")
    public SecretRequest secret(@PathVariable String code, @PathVariable Long id, @Valid @RequestBody SecretRequest body,
                                @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        ownPosts.markSecret(board, id, principal.getUserId(), body.secret(), access.permissions(authentication, board, id));
        return body;
    }

    @PostMapping("/not-ad")
    @Operation(summary = "광고가 아닙니다", description = "AI가 광고로 보고 비밀글로 바꾼 내 글(글 보기의 heldAd가 CLOSED)이 광고가 아니라고 게시판 관리자에게 알림. "
            + "state는 새 heldAd. 관리자가 이미 확인했으면 409, 내 글이 아니면 404")
    public AppDone<AiHeldPosts.Note> notAd(@PathVariable String code, @PathVariable Long id,
                                           @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        held.object(access.open(code), id, principal.getUserId());
        return new AppDone<>(null, held.note(id));
    }

    @PostMapping("/comments/{commentId}/not-ad")
    @Operation(summary = "댓글: 광고가 아닙니다", description = "AI가 광고로 보고 비밀 댓글로 바꾼 내 댓글(댓글 목록의 heldAd가 CLOSED)이 광고가 아니라고 게시판 관리자에게 알림. "
            + "state는 새 heldAd. 관리자가 이미 확인했으면 409, 내 댓글이 아니면 404")
    public AppDone<AiHeldPosts.Note> commentNotAd(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                                                  @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        heldComments.object(access.open(code), id, commentId, principal.getUserId());
        return new AppDone<>(null, AiHeldPosts.Note.OBJECTED);
    }

    /** {@code type}: {@code UP} (추천) or {@code DOWN} (비추천). */
    public record VoteRequest(VoteType type) {
    }

    @PutMapping(value = "/vote", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "추천·비추천 정하기", description = "내 추천을 type(UP 추천, DOWN 비추천)으로 둠. 같은 요청을 다시 보내도 취소되지 "
            + "않으므로 답을 못 받으면 그대로 다시 보내면 됨. 웹과 같은 규칙(내 글은 403 등)")
    public AppDone<ArticleVotes> setVote(@PathVariable String code, @PathVariable Long id, @RequestBody VoteRequest body,
                                         @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                         Authentication authentication) {
        return voted(code, id, principal, authentication, (board, permissions) ->
                votes.set(board, id, principal.getUserId(), typeOf(body), permissions));
    }

    @DeleteMapping("/vote")
    @Operation(summary = "추천·비추천 취소", description = "누른 것이 없으면 그대로(200)")
    public AppDone<ArticleVotes> clearVote(@PathVariable String code, @PathVariable Long id,
                                           @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                           Authentication authentication) {
        return voted(code, id, principal, authentication, (board, permissions) ->
                votes.clear(board, id, principal.getUserId(), permissions));
    }

    private static VoteType typeOf(VoteRequest body) {
        if (body == null || body.type() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "type", "추천 종류(type)를 보내 주세요.");
        }
        return body.type();
    }

    private AppDone<ArticleVotes> voted(String code, Long id, DatabaseUserPrincipal principal,
                                        Authentication authentication, BiFunction<Board, BoardPermissions, String> change) {
        var board = access.open(code);
        try {
            var message = change.apply(board, access.permissions(authentication, board));
            return new AppDone<>(message, votes.panel(board, id, principal.getUserId()));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(HttpStatus.CONFLICT, "이미 처리 중입니다. 잠시 후 다시 확인해 주세요.");
        }
    }

    @DeleteMapping("/link-summary")
    @Operation(summary = "내 글의 링크 요약 지우기", description = "글쓴이만. address는 글 보기의 links에서 받은 주소. 이미 지웠으면 그대로")
    public Map<String, Boolean> removeLinkSummary(@PathVariable String code, @PathVariable Long id, @RequestParam String address,
                                                  @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                                  Authentication authentication) {
        linkSummaries.remove(access.openReadable(code, authentication), id, principal.getUserId(), address);
        return Map.of("removed", true);
    }

    @PutMapping("/scrap")
    @Operation(summary = "스크랩", description = "이미 스크랩했으면 그대로")
    public Map<String, Boolean> scrap(@PathVariable String code, @PathVariable Long id,
                                      @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                      Authentication authentication) {
        var board = access.open(code);
        scraps.scrap(board, id, principal.getUserId(), access.permissions(authentication, board));
        return Map.of("scrapped", true);
    }

    @DeleteMapping("/scrap")
    @Operation(summary = "스크랩 취소")
    public Map<String, Boolean> unscrap(@PathVariable String code, @PathVariable Long id,
                                        @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        access.open(code);
        scraps.unscrap(id, principal.getUserId());
        return Map.of("scrapped", false);
    }

    @PutMapping("/comments-closed")
    @Operation(summary = "댓글 닫기", description = "내 글에 아무도 댓글과 답글을 쓰지 못하게 함(이미 닫혔으면 그대로). 글 보기의 "
            + "canCloseComments가 true일 때만")
    public Map<String, Boolean> closeComments(@PathVariable String code, @PathVariable Long id,
                                              @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                              Authentication authentication) {
        return commentsClosed(code, id, true, principal, authentication);
    }

    @DeleteMapping("/comments-closed")
    @Operation(summary = "댓글 열기", description = "관리자가 닫은 것은 글쓴이가 열 수 없음(403)")
    public Map<String, Boolean> openComments(@PathVariable String code, @PathVariable Long id,
                                             @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                             Authentication authentication) {
        return commentsClosed(code, id, false, principal, authentication);
    }

    private Map<String, Boolean> commentsClosed(String code, Long id, boolean closed, DatabaseUserPrincipal principal,
                                                Authentication authentication) {
        var board = access.open(code);
        var permissions = access.permissions(authentication, board, id);
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        closing.close(board, id, principal.getUserId(), closed, permissions.moderate());
        return Map.of("closed", closed);
    }
}
