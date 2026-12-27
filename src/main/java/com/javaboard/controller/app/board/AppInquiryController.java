package com.javaboard.controller.app.board;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.app.AppInquiryForm;
import com.javaboard.dto.app.AppInquiryRequest;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.inquiry.GuestInquiryService;
import com.javaboard.service.board.skin.BoardSkins;
import com.javaboard.service.board.skin.GuestInquiryBoardSkin;
import com.javaboard.service.request.RequestKeys;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Asking on a 상담 문의 board ({@link GuestInquiryService}) from the app, as members do on the web. Members only: a
 * visitor's question goes through the web's form, whose Turnstile check an app request has no way to pass. The member's
 * questions and the answers are read as posts ({@link AppBoardController}).
 */
@RestController
@RequestMapping(value = AppInquiryController.PATH, produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Inquiries", description = "회원 앱: 상담 문의")
public class AppInquiryController {

    public static final String PATH = "/api/v1/boards/{code}/" + GuestInquiryBoardSkin.FORM;

    private final BoardAccess access;
    private final BoardSkins skins;
    private final GuestInquiryService inquiries;
    private final CheckedForms forms;
    private final RequestKeys once;

    public AppInquiryController(BoardAccess access, BoardSkins skins, GuestInquiryService inquiries, CheckedForms forms,
                                RequestKeys once) {
        this.access = access;
        this.skins = skins;
        this.inquiries = inquiries;
        this.forms = forms;
        this.once = once;
    }

    @GetMapping
    @Operation(summary = "상담 문의 폼 정보", description = "이름·연락처·내용의 처음 값과 동의서. 상담 문의 게시판이 아니면 404, 글쓰기 권한이 없으면 403")
    public AppInquiryForm form(@PathVariable String code, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                               Authentication authentication) {
        var board = board(code, authentication);
        return AppInquiryForm.of(inquiries.blank(board, principal.getUserId()), inquiries.consent().orElse(null));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "상담 문의 보내기", description = "title, name, contact, content, agreeInquiry(true). 늘 비밀글로 저장되고 "
            + "답변은 글 보기의 댓글로 봄. 동의서가 준비되지 않았으면 409." + RequestKeys.DOCS)
    public void submit(@PathVariable String code, @RequestBody AppInquiryRequest request,
                       @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = board(code, authentication);
        var form = forms.checked(request.toForm());
        once.once(principal.getUserId(), key, "inquiry:" + board.getCode(), Boolean.class, () -> {
            inquiries.submit(board, form, principal.getUserId(), access.permissions(authentication, board));
            return true;
        });
    }

    private Board board(String code, Authentication authentication) {
        var board = skins.requireWriteForm(access.open(code), GuestInquiryBoardSkin.FORM);
        BoardAccess.require(access.permissions(authentication, board).write(), "이 게시판에 글을 쓸 권한이 없습니다.");
        return board;
    }
}
