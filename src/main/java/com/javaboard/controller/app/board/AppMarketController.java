package com.javaboard.controller.app.board;

import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.market.MarketStatus;
import com.javaboard.service.market.MarketTrades;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Switching a 중고장터 trade's status in the app, with the web's rules (MarketController).
 * Boards of other skins answer 404.
 */
@RestController
@RequestMapping(value = "/api/v1/boards/{code}", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Board skins", description = "회원 앱: 중고장터 상태")
public class AppMarketController {

    @Schema(description = "거래 상태")
    public record MarketStatusRequest(MarketStatus status) {
    }

    private final BoardAccess access;
    private final MarketTrades trades;

    public AppMarketController(BoardAccess access, MarketTrades trades) {
        this.access = access;
        this.trades = trades;
    }

    @PutMapping(value = "/articles/{id}/market-status", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "중고장터: 거래 상태 바꾸기", description = "글쓴이나 게시판 관리자가 status를 바꿈(웹의 상태 버튼과 같은 규칙)")
    public void marketStatus(@PathVariable String code, @PathVariable Long id, @RequestBody MarketStatusRequest request,
                             @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        if (request.status() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "거래 상태를 고르세요.");
        }
        trades.change(board, id, principal.getUserId(), access.permissions(authentication, board).manage(),
                request.status());
    }
}
