package com.javaboard.service.app;

import com.javaboard.service.system.JobLabel;
import com.javaboard.domain.app.AppSession;
import com.javaboard.dto.app.AppTokens;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.app.AppSessionRepository;
import com.javaboard.repository.member.SessionAccount;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.SessionAccountGuard;
import com.javaboard.service.member.LastLoginService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Sign-ins of the member app ({@link AppSession}): issues a short access token and a refresh token, trades a refresh
 * token for a new pair (both change, and the sign-in lasts another {@code app.login_keep_days}), and finds the
 * sign-in behind an access token. Tokens are 256 random bits; only their SHA-256 is stored. A sign-in ends when the
 * member signs out, the account is no longer ACTIVE, or its password changes.
 */
@Service
public class AppSessionService {

    /**
     * Who an access token stands for. {@code mcpClientId}: the AI app the sign-in is for (MCP connector), {@code null}
     * for the member app; each takes only its own kind ({@code AppTokenAuthentication}, {@code McpTokenAuthentication}).
     */
    public record SignedIn(Long sessionId, Long userId, SessionAccount account, Long mcpClientId) {

        public boolean mcp() {
            return mcpClientId != null;
        }
    }

    static final String SIGN_IN_AGAIN = "로그인이 만료되었습니다. 다시 로그인해 주세요.";
    private static final int DEVICE_NAME_LENGTH = 100;
    private static final int USER_AGENT_LENGTH = 300;
    private static final Logger log = LoggerFactory.getLogger(AppSessionService.class);

    private final AppSessionRepository sessions;
    private final UserRepository users;
    private final AppSettings settings;
    private final LastLoginService lastLogins;

    public AppSessionService(AppSessionRepository sessions, UserRepository users, AppSettings settings,
                             LastLoginService lastLogins) {
        this.sessions = sessions;
        this.users = users;
        this.settings = settings;
        this.lastLogins = lastLogins;
    }

    /** A new sign-in for a member whose password just passed. */
    @Transactional
    public AppTokens signIn(Long userId, String deviceName, String ipAddress, String userAgent) {
        return signIn(userId, deviceName, null, ipAddress, userAgent);
    }

    /**
     * A new sign-in of the AI app {@code mcpClientId} for a member who just allowed it (MCP connector). A 401 for an
     * account gone meanwhile leaves the caller's transaction (the used code) to commit.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public AppTokens signInMcp(Long userId, Long mcpClientId, String appName, String ipAddress, String userAgent) {
        return signIn(userId, appName, mcpClientId, ipAddress, userAgent);
    }

    private AppTokens signIn(Long userId, String deviceName, Long mcpClientId, String ipAddress, String userAgent) {
        var session = new AppSession(userId, currentFingerprint(userId).orElseThrow(
                () -> new BusinessException(HttpStatus.UNAUTHORIZED, SIGN_IN_AGAIN)),
                cut(deviceName, DEVICE_NAME_LENGTH), mcpClientId, ipAddress, cut(userAgent, USER_AGENT_LENGTH));
        var tokens = renew(session, ipAddress, userAgent);
        sessions.save(session);
        return tokens;
    }

    /**
     * New tokens for a refresh token that is still good; the old pair stops working. 401 when the token is unknown,
     * used already or ran out, or the account changed (no longer ACTIVE, new password): the app signs in again. An AI
     * app's refresh token (MCP connector) is refused here.
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public AppTokens refresh(String refreshToken, String ipAddress, String userAgent) {
        return refresh(refreshToken, null, ipAddress, userAgent);
    }

    /** {@link #refresh} for the AI app {@code mcpClientId}: only that app's own sign-ins. */
    @Transactional(noRollbackFor = BusinessException.class)
    public AppTokens refreshMcp(String refreshToken, Long mcpClientId, String ipAddress, String userAgent) {
        return refresh(refreshToken, java.util.Objects.requireNonNull(mcpClientId), ipAddress, userAgent);
    }

    private AppTokens refresh(String refreshToken, Long mcpClientId, String ipAddress, String userAgent) {
        var session = sessions.findByRefreshTokenHash(hash(refreshToken))
                .filter(found -> java.util.Objects.equals(found.getMcpClientId(), mcpClientId))
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, SIGN_IN_AGAIN));
        if (!Instant.now().isBefore(session.getRefreshExpiresAt()) || !accountUnchanged(session)) {
            sessions.delete(session);
            throw new BusinessException(HttpStatus.UNAUTHORIZED, SIGN_IN_AGAIN);
        }
        var tokens = renew(session, ipAddress, userAgent);
        // Using the app counts as signing in (last login, daily sign-in points), as a new web session would.
        lastLogins.record(session.getUserId(), ipAddress);
        return tokens;
    }

    /** The sign-in behind a current access token whose account is unchanged; empty otherwise. */
    @Transactional(readOnly = true)
    public Optional<SignedIn> find(String accessToken) {
        return sessions.findTokenCheck(hash(accessToken))
                .filter(session -> Instant.now().isBefore(session.accessExpiresAt()))
                .filter(session -> SessionAccountGuard.fingerprint(session.passwordHash()).equals(session.passwordFingerprint()))
                .map(session -> new SignedIn(session.id(), session.userId(), session.account(), session.mcpClientId()));
    }

    /**
     * Keeps the sign-in the member just changed their password from, with new tokens; their other sign-ins end (the
     * web keeps the session the change was made in the same way). 401 when the sign-in or the account is gone.
     */
    @Transactional
    public AppTokens keepAfterPasswordChange(Long sessionId, String ipAddress, String userAgent) {
        var session = sessions.findById(sessionId)
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, SIGN_IN_AGAIN));
        session.keepWithPassword(currentFingerprint(session.getUserId())
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, SIGN_IN_AGAIN)));
        return renew(session, ipAddress, userAgent);
    }

    /** Ends one sign-in (signing out on the device). */
    @Transactional
    public void signOut(Long sessionId) {
        sessions.deleteById(sessionId);
    }

    /** Drops sign-ins whose refresh token ran out. */
    @JobLabel("만료된 앱 로그인 지우기")
    @Scheduled(fixedDelayString = "${javaboard.app.cleanup-interval:6h}", initialDelayString = "${javaboard.app.cleanup-delay:10m}")
    @Transactional
    public void deleteExpired() {
        int deleted = sessions.deleteExpired(Instant.now());
        if (deleted > 0) {
            log.info("Deleted {} expired app sign-ins", deleted);
        }
    }

    private AppTokens renew(AppSession session, String ipAddress, String userAgent) {
        var current = settings.current();
        var now = Instant.now();
        var accessToken = newToken();
        var refreshToken = newToken();
        var accessExpires = now.plus(current.accessTokenLifetime());
        var refreshExpires = now.plus(current.loginKeep());
        session.renew(hash(accessToken), accessExpires, hash(refreshToken), refreshExpires, ipAddress,
                cut(userAgent, USER_AGENT_LENGTH));
        return new AppTokens("Bearer", accessToken, accessExpires, refreshToken, refreshExpires);
    }

    private boolean accountUnchanged(AppSession session) {
        return currentFingerprint(session.getUserId()).filter(session.getPasswordFingerprint()::equals).isPresent();
    }

    /** The fingerprint of the account's password while it is ACTIVE; empty for a blocked, withdrawn or gone one. */
    private Optional<String> currentFingerprint(Long userId) {
        return users.findActiveSessionAccount(userId).map(account -> SessionAccountGuard.fingerprint(account.passwordHash()));
    }

    private static String newToken() {
        return AppSecrets.newSecret();
    }

    private static String hash(String token) {
        return AppSecrets.hash(token);
    }

    private static String cut(String text, int length) {
        if (text == null || text.isBlank()) {
            return null;
        }
        var stripped = text.strip();
        return stripped.length() > length ? stripped.substring(0, length) : stripped;
    }
}
