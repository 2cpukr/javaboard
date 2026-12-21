package com.javaboard.controller.board;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleService;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.skin.OneLinePosts;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Writing and changing posts in the list of a board whose skin has no post pages (한줄, {@link OneLinePosts}): one
 * line of text is the post's title and its text. Deleting uses the usual {@code POST /boards/<code>/<id>/delete}. A
 * refused line goes back to the list with the reason and what was typed ({@code lineError}, {@code lineText},
 * {@code lineEditing} for a line being changed).
 */
@SitePage
public class OneLineController {

    private final BoardAccess access;
    private final ArticleService service;
    private final OneLinePosts lines;

    public OneLineController(BoardAccess access, ArticleService service, OneLinePosts lines) {
        this.access = access;
        this.service = service;
        this.lines = lines;
    }

    @PostMapping("/boards/{code}/lines")
    public String write(@PathVariable String code, @RequestParam(defaultValue = "") String text,
                        @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                        RedirectAttributes redirect) {
        var board = lineBoard(code);
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.write(), "이 게시판에 글을 쓸 권한이 없습니다.");
        return save(board, 1, null, text, redirect, form -> service.write(board, principal.getUserId(), form, permissions));
    }

    @PostMapping("/boards/{code}/lines/{id}")
    public String edit(@PathVariable String code, @PathVariable Long id, @RequestParam(defaultValue = "") String text,
                       @RequestParam(defaultValue = "1") int page, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                       Authentication authentication, RedirectAttributes redirect) {
        var board = lineBoard(code);
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        return save(board, page, id, text, redirect, form -> {
            service.edit(board, id, principal.getUserId(), form, permissions);
            return id;
        });
    }

    private Board lineBoard(String code) {
        return lines.lineBoard(access.open(code));
    }

    /** Saves the line and shows it in the list, or goes back with why it was refused. */
    private String save(Board board, int page, Long id, String text, RedirectAttributes redirect, Saving saving) {
        var line = text.strip();
        var list = "redirect:/boards/" + board.getCode() + (page > 1 ? "?page=" + page : "");
        try {
            return list + "#line-" + saving.save(lines.form(line));
        } catch (BusinessException e) {
            if (!FormErrors.shownOnForm(e)) {
                throw e;
            }
            redirect.addFlashAttribute("lineError", e.getMessage());
            redirect.addFlashAttribute("lineText", line);
            redirect.addFlashAttribute("lineEditing", id);
            return list + (id == null ? "#line-form" : "#line-" + id);
        }
    }

    @FunctionalInterface
    private interface Saving {
        Long save(ArticleForm form);
    }
}
