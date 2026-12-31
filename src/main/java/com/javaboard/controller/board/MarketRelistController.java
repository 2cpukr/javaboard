package com.javaboard.controller.board;

import com.javaboard.controller.board.PostFormPage.Mode;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleForm;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.market.MarketRelisting;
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
 * 끌어 올리기 on a 중고장터 post ({@code /boards/<code>/<id>/relist}): its author writes a new post on the post form,
 * filled in with the old one ({@link MarketRelisting}).
 */
@SitePage
public class MarketRelistController {

    private final BoardAccess access;
    private final MarketRelisting relisting;
    private final PostFormPage page;
    private final WriteWaits waits;

    public MarketRelistController(BoardAccess access, MarketRelisting relisting, PostFormPage page,
                                  WriteWaits waits) {
        this.waits = waits;
        this.access = access;
        this.relisting = relisting;
        this.page = page;
    }

    @GetMapping("/boards/{code}/{id}/relist")
    public String form(@PathVariable String code, @PathVariable Long id,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication, Model model) {
        var board = writable(code, authentication);
        var form = relisting.form(board, id, principal.getUserId());
        var permissions = access.permissions(authentication, board);
        waits.requirePostOpen(permissions);
        model.addAttribute("formNote", relisting.note(board, id, principal.getUserId()));
        return page.show(model, board, permissions, Mode.RELIST, id, true, form);
    }

    @PostMapping("/boards/{code}/{id}/relist")
    public String relist(@PathVariable String code, @PathVariable Long id, @Valid @ModelAttribute("form") ArticleForm form,
                         BindingResult result, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                         Authentication authentication, Model model) {
        var board = writable(code, authentication);
        // Checked before the form's own errors: the page they are shown on has the old post's text and files.
        relisting.form(board, id, principal.getUserId());
        model.addAttribute("formNote", relisting.note(board, id, principal.getUserId()));
        var permissions = access.permissions(authentication, board);
        return page.submit(result, model, board, permissions, Mode.RELIST, id, true, form,
                () -> relisting.relist(board, id, principal.getUserId(), form, permissions));
    }

    private Board writable(String code, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        BoardAccess.require(access.permissions(authentication, board).write(), "이 게시판에 글을 쓸 권한이 없습니다.");
        return board;
    }
}
