package com.javaboard.controller.app.member;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.mcp.McpAuthorizationService;
import com.javaboard.service.mcp.McpHiddenMembers;
import com.javaboard.service.mcp.McpMemberCard;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 마이페이지 "AI 앱(MCP)" for the app ({@link McpMemberCard}): keeping one's posts and comments away from AI apps, the
 * address to connect an AI app with, and ending the ones allowed. 404 while the MCP connector is closed to everyone.
 */
@RestController
@RequestMapping(value = "/api/v1/me/ai", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - AI apps", description = "회원 앱: AI 앱(MCP) 연결")
public class AppAiController {

    /** Whether to keep one's writing away from AI apps; said either way, so an empty body changes nothing. */
    public record Choice(@NotNull(message = "hide를 true나 false로 보내세요.") Boolean hide) {
    }

    private final McpMemberCard card;
    private final McpHiddenMembers hidden;
    private final McpAuthorizationService authorization;
    private final CheckedForms forms;

    public AppAiController(McpMemberCard card, McpHiddenMembers hidden, McpAuthorizationService authorization,
                           CheckedForms forms) {
        this.card = card;
        this.hidden = hidden;
        this.authorization = authorization;
        this.forms = forms;
    }

    @GetMapping
    @Operation(summary = "AI 앱(MCP) 화면 정보", description = "내 글을 AI 앱에 보이지 않기, 연결 주소, 연결된 AI 앱(웹 마이페이지와 같음). "
            + "사이트가 AI 앱 연결을 닫아 두었으면 404")
    public McpMemberCard.Card card(@AuthenticationPrincipal DatabaseUserPrincipal principal, HttpServletRequest request) {
        return card.of(principal.getUserId(), request)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "AI 앱 연결을 사용하지 않습니다."));
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "내 글·댓글을 AI 앱에 보이지 않기", description = "{\"hide\": true 또는 false}")
    public void choose(@RequestBody Choice choice, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        hidden.choose(principal.getUserId(), forms.checked(choice).hide());
    }

    @DeleteMapping("/apps/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "AI 앱 연결 끊기", description = "목록의 id. 내 연결이 아니면 404")
    public void disconnect(@PathVariable Long id, @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        authorization.disconnect(principal.getUserId(), id);
    }
}
