package com.javaboard.controller.mcp;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.security.AdminAccounts;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.RateLimiter;
import com.javaboard.security.SecurityFailureAuditor;
import com.javaboard.security.mcp.McpRateLimit;
import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.service.mcp.McpAddresses;
import com.javaboard.service.mcp.McpBlockedApps;
import com.javaboard.service.mcp.McpCaller;
import com.javaboard.service.mcp.McpOAuthChallenge;
import com.javaboard.service.mcp.McpServer;
import com.javaboard.service.mcp.McpSettings;
import com.javaboard.service.mcp.McpWritingApps;
import com.javaboard.service.restriction.SiteRestrictions;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;

/**
 * The MCP endpoints AI apps connect to: {@value McpAddresses#GUEST_PATH} reads as a visitor (no sign-in) and
 * {@value McpAddresses#MEMBER_PATH} as the member who allowed the AI app (an AI app token, checked before this by
 * {@code AppTokenAuthentication#mcpFilter}; without one, 401 tells the app where to sign in). Each is open only while
 * administrators switched it on (404 otherwise), counted against its own request limit ({@link McpRateLimit}), and
 * refuses a browser page of another site ({@code Origin}, 403). POST only (GET and DELETE: 405, no streams or sessions).
 */
@RestController
public class McpController {

    private final McpServer server;
    private final McpSettings settings;
    private final McpRateLimit rateLimit;
    private final McpAddresses addresses;
    private final McpBlockedApps blockedApps;
    private final McpWritingApps writingApps;
    private final SiteRestrictions restrictions;
    private final AdminAccounts adminAccounts;
    private final SecurityFailureAuditor auditor;
    private final JsonMapper json = JsonMapper.builder().build();

    public McpController(McpServer server, McpSettings settings, McpRateLimit rateLimit, McpAddresses addresses,
                         McpBlockedApps blockedApps, McpWritingApps writingApps, AdminAccounts adminAccounts,
                         SecurityFailureAuditor auditor, SiteRestrictions restrictions) {
        this.restrictions = restrictions;
        this.server = server;
        this.settings = settings;
        this.rateLimit = rateLimit;
        this.addresses = addresses;
        this.blockedApps = blockedApps;
        this.writingApps = writingApps;
        this.adminAccounts = adminAccounts;
        this.auditor = auditor;
    }

    @PostMapping(value = McpAddresses.GUEST_PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> guest(@RequestBody(required = false) String body, HttpServletRequest request) {
        if (!settings.guestEnabled()) {
            return ResponseEntity.notFound().build();
        }
        return handle(body, request, null, null, rateLimit.guest(request.getRemoteAddr()));
    }

    @PostMapping(value = McpAddresses.MEMBER_PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> member(@RequestBody(required = false) String body, HttpServletRequest request,
                                         Authentication authentication) {
        if (!settings.memberEnabled()) {
            return ResponseEntity.notFound().build();
        }
        if (authentication == null || !(authentication.getPrincipal() instanceof DatabaseUserPrincipal principal)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.WWW_AUTHENTICATE, McpOAuthChallenge.of(addresses, request))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"error\":\"unauthorized\",\"error_description\":\"로그인이 필요합니다.\"}");
        }
        // An administrator account (super, registered or appointed — active or not) may not read as a member through an
        // AI app; member MCP is for ordinary members only. This also catches a member who connected an app and was made
        // an administrator afterwards (the token keeps mapping to the user, so every call is checked here).
        if (adminAccounts.isAdmin(principal.getUserId())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                    .body("{\"error\":\"forbidden\",\"error_description\":\"관리자 계정으로는 AI 앱(MCP)을 쓸 수 없습니다. 회원 계정으로만 연결할 수 있습니다.\"}");
        }
        if (blockedApps.blocks(AppTokenAuthentication.mcpClientId(request).orElse(null))) {
            // A blocked AI app trying to read: record it in the common security log (under the per-address cap) so
            // administrators can see it, without the token value.
            auditor.recordFailure(AuditAction.ACCESS_DENIED, McpAddresses.MEMBER_PATH, "MCP_BLOCKED_APP",
                    request.getRemoteAddr(), SecurityFailureAuditor.userAgent(request));
            return ResponseEntity.status(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                    .body("{\"error\":\"forbidden\",\"error_description\":\"이 사이트는 이 AI 앱의 연결을 막았습니다.\"}");
        }
        return handle(body, request, authentication, principal.getUserId(), rateLimit.member(principal.getUserId(), request.getRemoteAddr()));
    }

    @RequestMapping(value = {McpAddresses.GUEST_PATH, McpAddresses.MEMBER_PATH},
            method = {RequestMethod.GET, RequestMethod.DELETE})
    public ResponseEntity<Void> noStream() {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).header(HttpHeaders.ALLOW, "POST").build();
    }

    private ResponseEntity<String> handle(String body, HttpServletRequest request, Authentication authentication,
                                          Long userId, Optional<Duration> wait) {
        if (!sameSiteOrigin(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (wait.isPresent()) {
            long seconds = Math.max(1, (wait.get().toMillis() + 999) / 1000);
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":-32000,\"message\":\""
                            + RateLimiter.TOO_MANY + "\"}}");
        }
        JsonNode message;
        try {
            message = body == null || body.isBlank() ? null : json.readTree(body);
        } catch (JacksonException malformed) {
            return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
                    .body("{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":-32700,\"message\":\"Parse error\"}}");
        }
        var app = AppTokenAuthentication.mcpClientId(request).orElse(null);
        var caller = new McpCaller(authentication, userId, app,
                AppTokenAuthentication.mcpWrite(request) && !restrictions.readOnly() && writingApps.mayWrite(app), request.getRemoteAddr(),
                request.getHeader(HttpHeaders.USER_AGENT), addresses.site(request));
        var reply = server.handle(message, new McpServer.Headers(request.getHeader("MCP-Protocol-Version"),
                request.getHeader("Mcp-Method"), request.getHeader("Mcp-Name")), caller);
        if (reply.body() == null) {
            return ResponseEntity.status(reply.status()).build();
        }
        return ResponseEntity.status(reply.status()).contentType(MediaType.APPLICATION_JSON)
                .body(json.writeValueAsString(reply.body()));
    }

    /** No {@code Origin} (AI apps call from their servers), or this site's own: a page of another site may not call. */
    private boolean sameSiteOrigin(HttpServletRequest request) {
        var origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin == null) {
            return true;
        }
        try {
            var host = URI.create(origin).getHost();
            return host != null && (host.equalsIgnoreCase(request.getServerName())
                    || host.equalsIgnoreCase(URI.create(addresses.site(request)).getHost()));
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }
}
