package com.javaboard.controller.app;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.app.AppDone;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.dto.poll.PollEditing;
import com.javaboard.dto.poll.PollForm;
import com.javaboard.dto.poll.PollView;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.poll.PollQueryService;
import com.javaboard.service.poll.PollService;
import com.javaboard.service.poll.PollVoteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * A post's poll in the app, as on the web (PollController): its author makes, changes (only the end once members
 * voted), closes and deletes it; members vote once. Answers carry the poll as the member now sees it.
 */
@RestController
@RequestMapping(value = "/api/v1/boards/{code}/articles/{id}/poll", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Polls", description = "회원 앱: 글의 투표")
public class AppPollController {

    /** Reads under the boards that need a signed-in member (see SecurityConfig). */
    public static final String FORM_PATH = "/api/v1/boards/*/articles/*/poll/form";

    private final BoardAccess access;
    private final ArticleQueryService articles;
    private final PollService polls;
    private final PollQueryService query;
    private final PollVoteService votes;
    private final CheckedForms forms;

    public AppPollController(BoardAccess access, ArticleQueryService articles, PollService polls, PollQueryService query,
                             PollVoteService votes, CheckedForms forms) {
        this.access = access;
        this.articles = articles;
        this.polls = polls;
        this.query = query;
        this.votes = votes;
        this.forms = forms;
    }

    /** {@code options}: the chosen option ids. */
    public record VoteRequest(List<Long> options) {
    }

    @GetMapping
    @Operation(summary = "투표 보기", description = "결과는 공개 방법에 따라(options[].votes·percent), 내가 고른 항목(mine), 할 수 있는 일(canVote 등)")
    public PollView view(@PathVariable String code, @PathVariable Long id,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        var poll = poll(board, id, memberId(principal), access.permissions(authentication, board));
        if (poll == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "투표를 찾을 수 없습니다.");
        }
        return poll;
    }

    @GetMapping("/form")
    @Operation(summary = "투표 수정 값", description = "글쓴이만, 마감 전. locked면 마감 일시만 바꿀 수 있음")
    public PollEditing form(@PathVariable String code, @PathVariable Long id,
                            @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        return query.editing(access.openReadable(code, authentication), id, principal.getUserId());
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "투표 만들기", description = "내 글에. title, startsAt·endsAt(yyyy-MM-ddTHH:mm, 서비스 시간대, 시작이 비면 지금), "
            + "options(2~10개), multiple, maxChoices, resultVisibility")
    public AppDone<PollView> create(@PathVariable String code, @PathVariable Long id, @RequestBody PollForm form,
                                    @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                    Authentication authentication) {
        var board = access.openReadable(code, authentication);
        try {
            polls.create(board, id, principal.getUserId(), forms.checked(form));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(HttpStatus.CONFLICT, "이 글에는 이미 투표가 있습니다.");
        }
        return done(board, id, principal, authentication, "투표를 만들었습니다.");
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "투표 수정", description = "만들기와 같은 값. 누가 투표했으면 마감 일시(endsAt)만 바뀝니다. 수정 값 조회에서 받은 "
            + "shown을 함께 보내면 그사이 바뀐 투표는 저장하지 않습니다(409)")
    public AppDone<PollView> edit(@PathVariable String code, @PathVariable Long id, @RequestBody PollForm form,
                                  @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                  Authentication authentication) {
        var board = access.openReadable(code, authentication);
        var editing = query.editing(board, id, principal.getUserId());
        if (editing.locked()) {
            form.keepAllButEnd(editing.form());
        } else {
            forms.checked(form);
        }
        editing.requireShownBy(form);
        polls.edit(board, id, principal.getUserId(), form);
        return done(board, id, principal, authentication, editing.locked() ? "투표 마감 일시를 바꿨습니다." : "투표를 수정했습니다.");
    }

    @PostMapping("/close")
    @Operation(summary = "투표 마감")
    public AppDone<PollView> close(@PathVariable String code, @PathVariable Long id,
                                   @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        polls.close(board, id, principal.getUserId());
        return done(board, id, principal, authentication, "투표를 마감했습니다.");
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "투표 삭제", description = "글쓴이(아무도 투표하지 않았을 때) 또는 게시판 관리자")
    public void delete(@PathVariable String code, @PathVariable Long id,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        polls.delete(board, id, principal.getUserId(), access.permissions(authentication, board));
    }

    @PostMapping(value = "/vote", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "투표하기", description = "options: 고른 항목 id. 한 번만, 바꿀 수 없음(409)")
    public AppDone<PollView> vote(@PathVariable String code, @PathVariable Long id, @RequestBody VoteRequest body,
                                  @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.open(code);
        String message;
        try {
            message = votes.vote(board, id, principal.getUserId(), body == null ? null : body.options(),
                    access.permissions(authentication, board));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(HttpStatus.CONFLICT, PollVoteService.ALREADY_VOTED);
        }
        return done(board, id, principal, authentication, message);
    }

    private AppDone<PollView> done(Board board, Long id, DatabaseUserPrincipal principal, Authentication authentication,
                                   String message) {
        return new AppDone<>(message, poll(board, id, principal.getUserId(), access.permissions(authentication, board)));
    }

    /** The poll as this member sees it ({@code null} when the post has none). */
    private PollView poll(Board board, Long id, Long memberId, BoardPermissions permissions) {
        var article = articles.findVisible(board, id, memberId, permissions.manage());
        return query.panel(id, memberId, memberId != null && article.isWrittenBy(memberId), permissions);
    }

    private static Long memberId(DatabaseUserPrincipal principal) {
        return principal == null ? null : principal.getUserId();
    }
}
