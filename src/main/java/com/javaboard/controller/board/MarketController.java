package com.javaboard.controller.board;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.market.MarketStatus;
import com.javaboard.service.market.MarketTrades;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * A 중고장터 post's author or a board manager switches its trade status ({@code POST /boards/<code>/<id>/market-status},
 * the 완료, 보류, 미판매 and 판매중 buttons) and lands back on the post; a refusal shows above the buttons
 * ({@code marketError}).
 */
@SitePage
public class MarketController {

    private final BoardAccess access;
    private final MarketTrades trades;

    public MarketController(BoardAccess access, MarketTrades trades) {
        this.access = access;
        this.trades = trades;
    }

    @PostMapping("/boards/{code}/{id}/market-status")
    public String change(@PathVariable String code, @PathVariable Long id, @RequestParam MarketStatus status,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                         RedirectAttributes redirect) {
        var board = access.open(code);
        var permissions = access.permissions(authentication, board);
        BoardAccess.require(permissions.read(), "이 게시판의 글을 볼 권한이 없습니다.");
        try {
            trades.change(board, id, principal.getUserId(), permissions.manage(), status);
        } catch (BusinessException e) {
            if (!FormErrors.shownOnForm(e)) {
                throw e;
            }
            redirect.addFlashAttribute("marketError", e.getMessage());
        }
        return "redirect:/boards/" + board.getCode() + "/" + id;
    }
}
