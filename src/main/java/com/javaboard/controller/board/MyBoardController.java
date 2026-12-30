package com.javaboard.controller.board;

import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.member.MyBoardsShape;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.MyBoards;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The star beside a board's name (board/list-box, and fragments/phone-top on a phone): the board goes into 내 게시판 or out
 * of it ({@link MyBoards}), and back to the same page of the list, whose menu then shows it. Their order and how a
 * wide screen shows them are a row of 내 정보 (my/info).
 */
@SitePage
public class MyBoardController {

    /** 내 정보 with the row left open, for the next press. */
    private static final String ROW = "redirect:/my/profile?edit=my-boards#row-my-boards";

    private final BoardAccess access;
    private final MyBoards myBoards;

    public MyBoardController(BoardAccess access, MyBoards myBoards) {
        this.access = access;
        this.myBoards = myBoards;
    }

    @PostMapping("/my/boards-shape")
    public String shape(@RequestParam MyBoardsShape shape, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        myBoards.shape(principal.getUserId(), shape);
        return ROW;
    }

    @PostMapping("/my/boards/{code}/{change}")
    public String change(@PathVariable String code, @PathVariable String change,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var boardId = access.open(code).getId();
        var seen = access.menu(authentication);
        switch (change) {
            case "up", "down" -> myBoards.move(principal.getUserId(), boardId, change.equals("up"), seen);
            case "drop" -> myBoards.keep(principal.getUserId(), boardId, false, seen);
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ROW;
    }

    @PostMapping("/boards/{code}/my-board")
    public String keep(@PathVariable String code, @RequestParam(defaultValue = "false") boolean mine,
                       @RequestParam(defaultValue = "1") int page,
                       @RequestParam(required = false) ArticleSearch.Field field, @RequestParam(required = false) String q,
                       @RequestParam(required = false) Long category, @RequestParam(defaultValue = "false") boolean photos,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                       RedirectAttributes flash) {
        var board = access.open(code);
        BoardAccess.require(access.permissions(authentication, board).list(), "이 게시판의 목록을 볼 권한이 없습니다.");
        try {
            myBoards.keep(principal.getUserId(), board.getId(), mine, access.menu(authentication));
        } catch (BusinessException e) {
            if (e.getStatus() != HttpStatus.CONFLICT) {
                throw e;
            }
            flash.addFlashAttribute("myBoardRefusal", e.getMessage());
        }
        return "redirect:/boards/" + board.getCode()
                + new ArticleSearch(field, q).in(category).photosOnly(photos).link(Math.max(page, 1));
    }
}
