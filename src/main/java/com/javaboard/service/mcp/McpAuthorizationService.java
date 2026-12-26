package com.javaboard.service.mcp;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.mcp.McpAuthCode;
import com.javaboard.domain.mcp.McpClient;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.app.AppTokens;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.app.AppSessionRepository;
import com.javaboard.repository.mcp.McpAuthCodeRepository;
import com.javaboard.security.AdminAccounts;
import com.javaboard.service.app.AppSecrets;
import com.javaboard.service.app.AppSessionService;
import com.javaboard.service.app.AppSignInCodeService;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.notification.NotificationService;
import com.javaboard.service.system.JobLabel;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * A member allowing an AI app to read the site as them (OAuth 2.1 authorization code with PKCE S256, MCP
 * authorization): the member says yes on the site, the browser carries a one-time code back to the app
 * ({@value #CODE_MINUTES} minutes, used once, bound to the app, the address and the challenge), and the app trades it
 * with its verifier for tokens. The tokens are those of an app sign-in that names the app ({@link AppSessionService}),
 * so they last and refresh like the member app's, end when the password changes, and work only on {@code /mcp/member}.
 * Members see and end these sign-ins on 내 정보 ({@link #CONNECTIONS}).
 */
@Service
public class McpAuthorizationService {

    /** One AI app sign-in of a member. */
    public record Connection(Long id, String appName, Instant connectedAt, Instant lastUsedAt, boolean write) {
    }

    /** New tokens and whether the member lets their app write. */
    public record Granted(AppTokens tokens, boolean write) {
    }

    /** The row "AI 앱" of the member's 내 정보. */
    public static final String CONNECTIONS = "/my/profile?edit=ai";
    static final long CODE_MINUTES = 5;
    static final String INVALID_CODE = "인증 코드가 맞지 않거나 만료되었습니다. 다시 연결하세요.";

    private final McpAuthCodeRepository codes;
    private final AppSessionService sessions;
    private final AppSessionRepository signIns;
    private final MemberLookup members;
    private final AuditRecorder auditRecorder;
    private final NotificationService notifications;
    private final AdminAccounts adminAccounts;

    public McpAuthorizationService(McpAuthCodeRepository codes, AppSessionService sessions, AppSessionRepository signIns,
                                   MemberLookup members, AuditRecorder auditRecorder,
                                   NotificationService notifications, AdminAccounts adminAccounts) {
        this.codes = codes;
        this.sessions = sessions;
        this.signIns = signIns;
        this.members = members;
        this.auditRecorder = auditRecorder;
        this.notifications = notifications;
        this.adminAccounts = adminAccounts;
    }

    /** A code for the app, after the member allowed it ({@code write}: also to write); audited as MEMBER_MCP_CONNECT. */
    @Transactional
    public String allow(Long userId, McpClient client, String redirectUri, String challenge, boolean write) {
        if (!AppSignInCodeService.validChallenge(challenge) || !McpClientService.redirects(client, redirectUri)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "연결 요청이 올바르지 않습니다.");
        }
        // Member MCP is for ordinary members only; an administrator account (any kind, active or not) may not connect an
        // AI app. The consent page already refuses an administrator, so this is the authoritative backstop.
        if (adminAccounts.isAdmin(userId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN,
                    "관리자 계정으로는 AI 앱을 연결할 수 없습니다. 회원 계정으로 로그인하세요.");
        }
        var user = members.requireActive(userId);
        var code = AppSecrets.newSecret();
        codes.save(new McpAuthCode(AppSecrets.hash(code), userId, client.getId(), redirectUri, challenge, write,
                Instant.now().plus(Duration.ofMinutes(CODE_MINUTES))));
        auditRecorder.recordMemberAction(AuditAction.MEMBER_MCP_CONNECT, user,
                "app=" + client.getClientName() + (write ? ", write=true" : ""));
        notifications.notify(userId, NotificationType.AI_APP, null, client.getId(), CONNECTIONS, client.getClientName());
        return code;
    }

    /** Tokens for a code the app got, with its verifier; {@code invalid_grant} otherwise (the code is used up). */
    @Transactional(noRollbackFor = McpOAuthException.class)
    public Granted exchange(McpClient client, String code, String verifier, String redirectUri, String ipAddress,
                            String userAgent) {
        var found = code == null || code.isBlank() ? null : codes.findByCodeHash(AppSecrets.hash(code)).orElse(null);
        if (found == null) {
            throw McpOAuthException.invalidGrant(INVALID_CODE);
        }
        codes.delete(found);
        if (!Instant.now().isBefore(found.getExpiresAt()) || !found.getClientId().equals(client.getId())
                || !found.getRedirectUri().equals(redirectUri)
                || !AppSignInCodeService.matches(verifier, found.getChallenge())) {
            throw McpOAuthException.invalidGrant(INVALID_CODE);
        }
        try {
            return new Granted(sessions.signInMcp(found.getUserId(), client.getId(), client.getClientName(),
                    found.isWriteAllowed(), ipAddress, userAgent), found.isWriteAllowed());
        } catch (BusinessException accountGone) {
            throw McpOAuthException.invalidGrant(INVALID_CODE);
        }
    }

    /** New tokens for the app's refresh token; {@code invalid_grant} when it is not good any more. */
    @Transactional(noRollbackFor = {McpOAuthException.class, BusinessException.class})
    public Granted refresh(McpClient client, String refreshToken, String ipAddress, String userAgent) {
        try {
            var tokens = sessions.refreshMcp(refreshToken == null ? "" : refreshToken, client.getId(), ipAddress, userAgent);
            return new Granted(tokens, sessions.find(tokens.accessToken()).map(AppSessionService.SignedIn::mcpWrite)
                    .orElse(false));
        } catch (BusinessException expired) {
            throw McpOAuthException.invalidGrant(expired.getMessage());
        }
    }

    /** The member's AI app sign-ins, last used first. */
    @Transactional(readOnly = true)
    public List<Connection> connections(Long userId) {
        return signIns.findMcpSignIns(userId).stream()
                .map(row -> new Connection((Long) row[0], (String) row[1], (Instant) row[2], (Instant) row[3],
                        (Boolean) row[4]))
                .toList();
    }

    /** Ends one of the member's AI app sign-ins; audited as MEMBER_MCP_DISCONNECT. 404 when it is not theirs. */
    @Transactional
    public void disconnect(Long userId, Long signInId) {
        var name = signIns.findMcpAppName(signInId, userId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "연결된 AI 앱을 찾을 수 없습니다."));
        var user = members.requireActive(userId);
        signIns.deleteMcpSignIn(signInId, userId);
        auditRecorder.recordMemberAction(AuditAction.MEMBER_MCP_DISCONNECT, user, "app=" + name);
    }

    /** Drops codes no app traded. */
    @JobLabel("만료된 AI 앱 연결 코드 지우기")
    @Scheduled(fixedDelayString = "${javaboard.app.cleanup-interval:6h}", initialDelayString = "${javaboard.app.cleanup-delay:10m}")
    @Transactional
    public void deleteExpired() {
        codes.deleteExpired(Instant.now());
    }
}
