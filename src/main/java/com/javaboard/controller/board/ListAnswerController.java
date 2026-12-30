package com.javaboard.controller.board;

import com.javaboard.dto.answer.AnswerView;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.ListChoice;
import com.javaboard.exception.SearchBusyException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.answer.BoardAnswers;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.ListChoices;
import com.javaboard.service.post.PostLister;
import com.javaboard.service.search.SearchQueries;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * What "AI 답 보기" over a searched list shows (site-ui/list-answer.js): asked with the list's own query string, and
 * with the check buttons the member left on, so the same posts are found, from the first page on; the search is not recorded again.
 */
@RestController
public class ListAnswerController {

    private final BoardAccess access;
    private final PostLister lister;
    private final SearchQueries searchQueries;
    private final BoardAnswers answers;
    private final ListChoices choices;

    public ListAnswerController(BoardAccess access, PostLister lister, SearchQueries searchQueries, BoardAnswers answers,
                                ListChoices choices) {
        this.choices = choices;
        this.access = access;
        this.lister = lister;
        this.searchQueries = searchQueries;
        this.answers = answers;
    }

    @PostMapping(value = "/boards/{code}/answer", produces = MediaType.APPLICATION_JSON_VALUE)
    public AnswerView answer(@PathVariable String code, @RequestParam(required = false) ArticleSearch.Field field,
                             @RequestParam String q, @RequestParam(required = false) Long category,
                             @RequestParam(defaultValue = "false") boolean photos, @RequestParam(required = false) String state,
                             @RequestParam(defaultValue = "false") boolean general,
                             @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.list(), "이 게시판의 목록을 볼 권한이 없습니다.");
        var viewerId = BoardPages.userId(principal);
        try {
            return answers.answer(board, permissions, lister.list(board, permissions, 1, searchQueries.board(field, q), category,
                    photos, new ListChoice(state, general).or(choices.of(board, viewerId)), viewerId), viewerId);
        } catch (SearchBusyException busy) {
            return AnswerView.none(busy.getMessage(), 0);
        }
    }
}
