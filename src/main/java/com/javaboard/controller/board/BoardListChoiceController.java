package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.board.ListChoice;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.ListChoices;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * A member presses a check button over a board's list ("일반판매", "판매중만"): kept for them ({@link ListChoices}), and
 * back to the list with its search. Visitors' check buttons are links instead (board/list-box).
 */
@SitePage
public class BoardListChoiceController {

    private final BoardAccess access;
    private final ListChoices choices;

    public BoardListChoiceController(BoardAccess access, ListChoices choices) {
        this.access = access;
        this.choices = choices;
    }

    @PostMapping("/boards/{code}/list-choice")
    public String keep(@PathVariable String code, @RequestParam(required = false) String state,
                       @RequestParam(defaultValue = "false") boolean general,
                       @RequestParam(required = false) ArticleSearch.Field field, @RequestParam(required = false) String q,
                       @RequestParam(required = false) Long category, @RequestParam(defaultValue = "false") boolean photos,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.open(code);
        BoardAccess.require(access.permissions(authentication, board).list(), "이 게시판의 목록을 볼 권한이 없습니다.");
        choices.keep(board, principal.getUserId(), new ListChoice(state, general));
        return "redirect:/boards/" + board.getCode() + new ArticleSearch(field, q).in(category).photosOnly(photos).link(1);
    }
}
