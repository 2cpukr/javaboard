package com.javaboard.controller.board;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.board.GuestInquiryForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.inquiry.GuestInquiryService;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.board.skin.GuestInquiryBoardSkin;
import com.javaboard.service.board.skin.SkinFields;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The 상담 문의 form ({@link GuestInquiryBoardSkin}, {@code /boards/<code>/contact}), open to visitors with the board's
 * write permission (SecurityConfig lets it through without sign-in): title, name, contact, text and the consent. After
 * sending, the page only says it was received ({@code ?sent}); the question is never shown back to a visitor.
 */
@SitePage
public class GuestInquiryController {

    private static final String PAGE = "board/contact";

    private final BoardAccess access;
    private final GuestInquiryService service;
    private final BoardSkins skins;
    private final SkinFields skinFields;

    public GuestInquiryController(BoardAccess access, GuestInquiryService service, BoardSkins skins, SkinFields skinFields) {
        this.access = access;
        this.service = service;
        this.skins = skins;
        this.skinFields = skinFields;
    }

    @GetMapping("/boards/{code}/" + GuestInquiryBoardSkin.FORM)
    public String form(@PathVariable String code, @RequestParam(required = false) String sent,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication, Model model) {
        var board = inquiryBoard(code, authentication);
        model.addAttribute("sent", sent != null);
        model.addAttribute("visitor", principal == null);
        return page(model, board, service.blank(board, BoardPages.userId(principal)));
    }

    @PostMapping("/boards/{code}/" + GuestInquiryBoardSkin.FORM)
    public String submit(@PathVariable String code, @Valid @ModelAttribute("form") GuestInquiryForm form,
                         BindingResult result, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                         Authentication authentication, Model model) {
        var board = inquiryBoard(code, authentication);
        if (!result.hasErrors()) {
            try {
                service.submit(board, form, BoardPages.userId(principal), access.permissions(authentication, board));
                return "redirect:/boards/" + board.getCode() + "/" + GuestInquiryBoardSkin.FORM + "?sent";
            } catch (BusinessException e) {
                if (!FormErrors.shownOnForm(e)) {
                    throw e;
                }
                FormErrors.reject(result, e);
            }
        }
        model.addAttribute("sent", false);
        model.addAttribute("visitor", principal == null);
        return page(model, board, form);
    }

    private Board inquiryBoard(String code, Authentication authentication) {
        return inquiryBoard(access, skins, code, authentication);
    }

    /** A 상담 문의 board the viewer may write on; other boards have no such address (404). */
    static Board inquiryBoard(BoardAccess access, BoardSkins skins, String code, Authentication authentication) {
        var board = access.open(code);
        if (!GuestInquiryBoardSkin.FORM.equals(skins.of(board.getSkin()).writeForm())) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "게시판을 찾을 수 없습니다.");
        }
        BoardAccess.require(access.permissions(authentication, board).write(), "이 게시판에 글을 쓸 권한이 없습니다.");
        return board;
    }

    private String page(Model model, Board board, GuestInquiryForm form) {
        model.addAttribute("board", BoardSummary.of(board));
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", form);
        }
        model.addAttribute("skinFields", skinFields.of(board));
        model.addAttribute("consent", service.consent().orElse(null));
        return PAGE;
    }
}
