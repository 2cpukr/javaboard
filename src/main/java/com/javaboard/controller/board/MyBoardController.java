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
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The star beside a board's name (board/list-box, and fragments/phone-top on a phone): the board goes into 내 게시판 or out
 * of it ({@link MyBoards}), and back to the same page of the list, whose menu then shows it. A page of 마이페이지 (my/boards)
 * has a switch for everything in the menu, their order and how a wide screen shows them.
 */
@SitePage
public class MyBoardController {

    private static final String BOARDS = "/my/boards";

    private final BoardAccess access;
    private final MyBoards myBoards;

    public MyBoardController(BoardAccess access, MyBoards myBoards) {
        this.access = access;
        this.myBoards = myBoards;
    }

    @GetMapping(BOARDS)
    public String boards(Authentication authentication, Model model) {
        model.addAttribute("groups", myBoards.groups(access.menu(authentication)));
        // Sent without loading the page anew, a change shows in the menu too (site-ui/swap-parts.js).
        model.addAttribute("menuMayChange", true);
        return "my/boards";
    }

    @PostMapping("/my/boards-shape")
    public String shape(@RequestParam MyBoardsShape shape, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        myBoards.shape(principal.getUserId(), shape);
        return "redirect:" + BOARDS;
    }

    @PostMapping(BOARDS + "/{key}/{change}")
    public String change(@PathVariable String key, @PathVariable String change,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                         RedirectAttributes flash) {
        var seen = access.menu(authentication);
        switch (change) {
            case "up", "down" -> myBoards.move(principal.getUserId(), key, change.equals("up"), seen);
            case "on", "off" -> orSay(flash, () -> myBoards.turn(principal.getUserId(), key, change.equals("on"), seen));
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return "redirect:" + BOARDS;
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
        orSay(flash, () -> myBoards.keep(principal.getUserId(), board.getId().toString(), mine, access.menu(authentication)));
        return "redirect:/boards/" + board.getCode()
                + new ArticleSearch(field, q).in(category).photosOnly(photos).link(Math.max(page, 1));
    }

    /** The next page says why there is no room for one more. */
    private static void orSay(RedirectAttributes flash, Runnable change) {
        try {
            change.run();
        } catch (BusinessException e) {
            if (e.getStatus() != HttpStatus.CONFLICT) {
                throw e;
            }
            flash.addFlashAttribute("myBoardRefusal", e.getMessage());
        }
    }
}
