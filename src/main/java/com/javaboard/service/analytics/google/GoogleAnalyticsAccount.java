package com.javaboard.service.analytics.google;

import com.javaboard.domain.analytics.GoogleAnalyticsConnection;
import com.javaboard.security.SecretBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Instant;
import java.util.Optional;

/**
 * The Google account an administrator connected: connecting, its access token, disconnecting. The refresh token is stored
 * sealed with the client's secret ({@link SecretBox}), so it is of no use without the server's environment; an access
 * token is only kept in memory. Google is asked outside any transaction.
 */
@Service
public class GoogleAnalyticsAccount {

    private static final Logger log = LoggerFactory.getLogger(GoogleAnalyticsAccount.class);

    /** How coming back from Google ended; the name is in the address of the screen that tells it. */
    public enum Outcome {
        CONNECTED(null),
        DENIED("구글에서 허용하지 않아 연결하지 않았습니다."),
        NOT_ALLOWED("애널리틱스를 보는 권한이 빠져 연결하지 않았습니다. 구글 화면에서 애널리틱스 항목에 체크하고 계속을 누르세요."),
        FAILED("구글 계정을 연결하지 못했습니다. 다시 해 보세요. 계속 안 되면 .env의 클라이언트 ID와 비밀값이 맞는지 확인하세요."),
        EXPIRED("연결하는 시간이 지났거나 다른 창에서 시작한 연결입니다. 다시 해 보세요.");

        private final String problem;

        Outcome(String problem) {
            this.problem = problem;
        }

        /** What to tell for a name in the address; {@code null} for success and for anything else. */
        public static String problemOf(String name) {
            for (var outcome : values()) {
                if (outcome.name().equals(name)) {
                    return outcome.problem;
                }
            }
            return null;
        }
    }

    /** An access token and the stored connection it is of. */
    private record Kept(Long connection, GoogleOAuthApp.Access access) {
    }

    private final GoogleOAuthApp app;
    private final GoogleAnalyticsConnections connections;
    private final SecretBox box;
    private Kept kept;

    public GoogleAnalyticsAccount(GoogleOAuthApp app, GoogleAnalyticsConnections connections) {
        this.app = app;
        this.connections = connections;
        this.box = app.registered() ? new SecretBox(app.secret(), "javaboard-google-analytics") : null;
    }

    public boolean registered() {
        return app.registered();
    }

    /** The connected account's address. */
    public Optional<String> email() {
        return registered() ? connections.current().map(GoogleAnalyticsConnection::getEmail) : Optional.empty();
    }

    public String consentUrl(String callback, String state) {
        return app.consentUrl(callback, state);
    }

    public Outcome connect(String code, String callback) {
        if (!registered() || code == null || code.isBlank()) {
            return Outcome.DENIED;
        }
        try {
            var grant = app.grant(code, callback);
            if (!grant.readsAnalytics()) {
                return Outcome.NOT_ALLOWED;
            }
            var sealed = box.seal(app.id(), grant.refreshToken());
            if (sealed.length() > GoogleAnalyticsConnection.LONGEST_TOKEN || grant.email().length() > 320) {
                return Outcome.FAILED;
            }
            connections.replace(grant.email(), sealed);
            return Outcome.CONNECTED;
        } catch (IOException e) {
            log.warn("Google did not finish connecting Analytics: {}", e.getMessage());
            return Outcome.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Outcome.FAILED;
        }
    }

    /** Forgets the account here; false when Google could not be told, so the permission still stands there. */
    public boolean disconnect() {
        boolean told = connections.current().map(this::revoke).orElse(true);
        connections.remove();
        return told;
    }

    private boolean revoke(GoogleAnalyticsConnection connection) {
        try {
            app.revoke(box.open(app.id(), connection.getRefreshToken()));
            return true;
        } catch (IOException | RuntimeException e) {
            log.warn("Google was not told that Analytics is disconnected: {}", e.getClass().getSimpleName());
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** @throws GoogleAnalyticsRefusal.Disconnected when there is no account or Google no longer takes it */
    synchronized String accessToken() throws IOException, InterruptedException {
        var connection = (registered() ? connections.current() : Optional.<GoogleAnalyticsConnection>empty())
                .orElseThrow(GoogleAnalyticsRefusal.Disconnected::new);
        if (kept == null || !kept.connection().equals(connection.getId()) || !Instant.now().isBefore(kept.access().until())) {
            kept = new Kept(connection.getId(), app.access(refreshToken(connection)));
        }
        return kept.access().token();
    }

    /** The token was refused (401): the next one is fetched anew. */
    synchronized void forgetToken() {
        kept = null;
    }

    private String refreshToken(GoogleAnalyticsConnection connection) {
        try {
            return box.open(app.id(), connection.getRefreshToken());
        } catch (IllegalStateException e) {
            throw new GoogleAnalyticsRefusal.Disconnected(); // Sealed with another client or secret.
        }
    }
}
