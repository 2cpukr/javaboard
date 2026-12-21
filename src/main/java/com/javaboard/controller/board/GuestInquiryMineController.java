package com.javaboard.controller.board;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.board.GuestInquiryLookup;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.inquiry.GuestInquiryFinder;
import com.javaboard.service.board.inquiry.GuestInquiryMine;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.board.skin.GuestInquiryBoardSkin;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.ArrayList;
import java.util.List;

/**
 * A visitor's own 상담 문의 ({@code /boards/<code>/contact/mine}, {@link GuestInquiryMine}): the contact and password
 * they gave find their questions, which this browser session then remembers for the board; each can be changed until
 * it is answered and deleted at any time. A wrong pair says only that nothing matched.
 */
@SitePage
public class GuestInquiryMineController {

    static final String PATH = "/" + GuestInquiryBoardSkin.FORM + "/mine";
    private static final String PAGE = "board/contact-mine";
    private static final String EDIT_PAGE = "board/contact-edit";

    private final BoardAccess access;
    private final BoardSkins skins;
    private final GuestInquiryMine mine;
    private final GuestInquiryFinder finder;

    public GuestInquiryMineController(BoardAccess access, BoardSkins skins, GuestInquiryMine mine,
                                      GuestInquiryFinder finder) {
        this.finder = finder;
        this.access = access;
        this.skins = skins;
        this.mine = mine;
    }

    @GetMapping("/boards/{code}" + PATH)
    public String list(@PathVariable String code, @RequestParam(required = false) String saved,
                       @RequestParam(required = false) String deleted, Authentication authentication,
                       HttpSession session, Model model) {
        var board = board(code, authentication);
        var ids = found(session, board);
        model.addAttribute("rows", ids.isEmpty() ? null : mine.rows(board, ids));
        model.addAttribute("saved", saved != null);
        model.addAttribute("deleted", deleted != null);
        if (!model.containsAttribute("lookup")) {
            model.addAttribute("lookup", new GuestInquiryLookup());
        }
        return page(model, board, PAGE);
    }

    @PostMapping("/boards/{code}" + PATH)
    public String find(@PathVariable String code, @ModelAttribute("lookup") GuestInquiryLookup lookup,
                       Authentication authentication, HttpSession session, Model model) {
        var board = board(code, authentication);
        var found = finder.find(board, lookup.getContact(), lookup.getPassword());
        var ids = found.ids();
        if (ids.isEmpty()) {
            model.addAttribute("rows", null);
            model.addAttribute("notFound", found.locked().isEmpty());
            found.locked().ifPresent(left -> model.addAttribute("lockedMinutes", Math.max(1, (left.toSeconds() + 59) / 60)));
            lookup.setPassword(null);
            return page(model, board, PAGE);
        }
        session.setAttribute(key(board), new ArrayList<>(ids));
        return "redirect:/boards/" + board.getCode() + PATH;
    }

    @GetMapping("/boards/{code}" + PATH + "/{id}/edit")
    public String editForm(@PathVariable String code, @PathVariable Long id, Authentication authentication,
                           HttpSession session, Model model) {
        var board = board(code, authentication);
        var article = mine.editable(board, owned(session, board, id));
        model.addAttribute("form", new ArticleForm(article.getTitle(), article.getContent(), false));
        model.addAttribute("articleId", id);
        return page(model, board, EDIT_PAGE);
    }

    @PostMapping("/boards/{code}" + PATH + "/{id}/edit")
    public String edit(@PathVariable String code, @PathVariable Long id, @Valid @ModelAttribute("form") ArticleForm form,
                       BindingResult result, Authentication authentication, HttpSession session, Model model) {
        var board = board(code, authentication);
        owned(session, board, id);
        if (!result.hasErrors()) {
            try {
                mine.edit(board, id, form.getTitle(), form.getContent());
                return "redirect:/boards/" + board.getCode() + PATH + "?saved";
            } catch (BusinessException e) {
                if (!FormErrors.shownOnForm(e)) {
                    throw e;
                }
                FormErrors.reject(result, e);
            }
        }
        model.addAttribute("articleId", id);
        return page(model, board, EDIT_PAGE);
    }

    @PostMapping("/boards/{code}" + PATH + "/{id}/delete")
    public String delete(@PathVariable String code, @PathVariable Long id, Authentication authentication,
                         HttpSession session) {
        var board = board(code, authentication);
        owned(session, board, id);
        mine.delete(board, id);
        var ids = new ArrayList<>(found(session, board));
        ids.remove(id);
        session.setAttribute(key(board), ids);
        return "redirect:/boards/" + board.getCode() + PATH + "?deleted";
    }

    private Board board(String code, Authentication authentication) {
        return GuestInquiryController.inquiryBoard(access, skins, code, authentication);
    }

    private static String key(Board board) {
        return "guestInquiry." + board.getId();
    }

    @SuppressWarnings("unchecked")
    private static List<Long> found(HttpSession session, Board board) {
        var ids = session.getAttribute(key(board));
        return ids instanceof List<?> list ? (List<Long>) list : List.of();
    }

    /** The question, when this session found it with its password; otherwise 404 as if it were not there. */
    private static Long owned(HttpSession session, Board board, Long id) {
        if (!found(session, board).contains(id)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "문의를 찾을 수 없습니다. 연락처와 비밀번호로 다시 확인해 주세요.");
        }
        return id;
    }

    private static String page(Model model, Board board, String page) {
        model.addAttribute("board", BoardSummary.of(board));
        return page;
    }
}
