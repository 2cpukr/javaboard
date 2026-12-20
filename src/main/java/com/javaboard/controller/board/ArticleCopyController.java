package com.javaboard.controller.board;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleCopyForm;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.ArticleCopyService;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * Board managers copying or moving a post ({@code board/copy}): the boards they manage, copy or move. Only managers of
 * the post's board reach the page (403 otherwise); a refused target shows on the form.
 */
@SitePage
public class ArticleCopyController {

    private static final String FORM = "board/copy";

    private final BoardAccess access;
    private final ArticleQueryService articles;
    private final ArticleCopyService copies;

    public ArticleCopyController(BoardAccess access, ArticleQueryService articles, ArticleCopyService copies) {
        this.access = access;
        this.articles = articles;
        this.copies = copies;
    }

    @GetMapping("/boards/{code}/{id}/copy")
    public String form(@PathVariable String code, @PathVariable Long id, Authentication authentication, Model model) {
        var form = new ArticleCopyForm();
        form.setTarget(code);
        return show(managed(code, authentication), id, authentication, model, form);
    }

    @PostMapping("/boards/{code}/{id}/copy")
    public String copy(@PathVariable String code, @PathVariable Long id, @Valid @ModelAttribute("form") ArticleCopyForm form,
                       BindingResult result, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                       Authentication authentication, Model model) {
        var source = managed(code, authentication);
        if (!result.hasErrors()) {
            try {
                var target = access.open(form.getTarget());
                var copyId = copies.copy(source, id, target, principal.getUserId(), access.permissions(authentication, source),
                        access.permissions(authentication, target), form.isMove());
                return "redirect:" + BoardPages.postPath(target.getCode(), copyId);
            } catch (BusinessException e) {
                FormErrors.reject(result, e);
            }
        }
        return show(source, id, authentication, model, form);
    }

    private Board managed(String code, Authentication authentication) {
        var board = access.open(code);
        BoardAccess.require(access.permissions(authentication, board).manage(), "게시판 관리자만 글을 복사·이동할 수 있습니다.");
        return board;
    }

    private String show(Board board, Long id, Authentication authentication, Model model, ArticleCopyForm form) {
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("article", articles.head(board, id));
        model.addAttribute("targets", access.managed(authentication));
        model.addAttribute("form", form);
        return FORM;
    }
}
