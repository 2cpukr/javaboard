package com.javaboard.service.mcp;

import com.javaboard.domain.mcp.McpClient;
import com.javaboard.repository.mcp.McpClientRepository;
import com.javaboard.service.app.AppSecrets;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.system.JobLabel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * AI apps registering themselves for the MCP connector (OAuth dynamic client registration, RFC 7591; apps may also
 * use a client ID metadata document instead, {@link McpDocumentClients}): public clients
 * only (no secret; PKCE proves the app at the token step). An app may be sent back only to the addresses it
 * registered: {@code https}, or {@code http} on this computer ({@code localhost}, {@code 127.0.0.1}, {@code [::1]})
 * for desktop apps, no fragment. One address may register at most {@value #PER_HOUR} apps an hour; apps no member
 * allowed are deleted after {@value #KEEP_DAYS} days.
 */
@Service
public class McpClientService implements AppliedLimits {

    public record Registered(String clientId, String clientName, List<String> redirectUris, Instant issuedAt) {
    }

    static final int PER_HOUR = 20;
    static final int KEEP_DAYS = 7;
    static final int MAX_REDIRECTS = 5;
    static final int MAX_REDIRECT_LENGTH = 500;
    static final int MAX_NAME_LENGTH = 100;
    static final String DEFAULT_NAME = "AI 앱";
    private static final Set<String> LOOPBACK = Set.of("localhost", "127.0.0.1", "[::1]", "::1");
    private static final Logger log = LoggerFactory.getLogger(McpClientService.class);

    private final McpClientRepository clients;
    private final McpDocumentClients documentClients;

    public McpClientService(McpClientRepository clients, McpDocumentClients documentClients) {
        this.clients = clients;
        this.documentClients = documentClients;
    }

    @Override
    public List<AppliedLimit> appliedLimits() {
        return List.of(AppliedLimit.fixed(210, "MCP", "AI 앱 등록", AppliedLimit.PER_ADDRESS,
                AppliedLimit.most("1시간", PER_HOUR, "번"), AppliedLimit.UNTIL_THE_PERIOD_ENDS));
    }

    /** Registers an app; {@code invalid_redirect_uri} or {@code invalid_client_metadata} for what cannot be kept. */
    @Transactional
    public Registered register(String clientName, List<String> redirectUris, String authMethod, String ipAddress) {
        if (authMethod != null && !authMethod.isBlank() && !"none".equals(authMethod)) {
            throw new McpOAuthException(HttpStatus.BAD_REQUEST, "invalid_client_metadata",
                    "token_endpoint_auth_method은 none만 됩니다(PKCE를 쓰는 공개 클라이언트).");
        }
        if (redirectUris == null || redirectUris.isEmpty() || redirectUris.size() > MAX_REDIRECTS
                || !redirectUris.stream().allMatch(McpClientService::allowedRedirect)) {
            throw new McpOAuthException(HttpStatus.BAD_REQUEST, "invalid_redirect_uri",
                    "redirect_uris는 https 주소(또는 이 컴퓨터의 http://localhost 주소)를 " + MAX_REDIRECTS + "개까지 주세요.");
        }
        if (clients.countByIpAddressAndCreatedAtAfter(ipAddress, Instant.now().minus(Duration.ofHours(1))) >= PER_HOUR) {
            throw new McpOAuthException(HttpStatus.TOO_MANY_REQUESTS, "invalid_request",
                    "앱 등록이 너무 많습니다. 잠시 후 다시 시도하세요.");
        }
        var client = clients.save(new McpClient(AppSecrets.newSecret(), name(clientName), List.copyOf(redirectUris),
                ipAddress));
        return new Registered(client.getClientId(), client.getClientName(), client.getRedirectUris(), client.getCreatedAt());
    }

    /**
     * The app with this client id: a registered one, or one known by its metadata document when the id is an https
     * address ({@link McpDocumentClients}, read on behalf of {@code ipAddress}).
     */
    public Optional<McpClient> find(String clientId, String ipAddress) {
        if (McpClientDocuments.isDocumentAddress(clientId)) {
            return documentClients.find(clientId, ipAddress);
        }
        return clientId == null || clientId.isBlank() || clientId.length() > 64 ? Optional.empty()
                : clients.findByClientId(clientId).filter(client -> client.getDocumentExpiresAt() == null);
    }

    /** Whether the app registered exactly this address. */
    public static boolean redirects(McpClient client, String redirectUri) {
        return redirectUri != null && client.getRedirectUris().contains(redirectUri);
    }

    @JobLabel("쓰지 않은 AI 앱 등록 지우기")
    @Scheduled(fixedDelayString = "${javaboard.app.cleanup-interval:6h}", initialDelayString = "${javaboard.app.cleanup-delay:10m}")
    @Transactional
    public void deleteUnused() {
        var before = Instant.now().minus(Duration.ofDays(KEEP_DAYS));
        clients.forgetAddresses(before);
        int deleted = clients.deleteUnused(before);
        if (deleted > 0) {
            log.info("Deleted {} AI app registrations no member allowed", deleted);
        }
    }

    static boolean allowedRedirect(String value) {
        if (value == null || value.isBlank() || value.length() > MAX_REDIRECT_LENGTH || value.contains("\n")) {
            return false;
        }
        try {
            var uri = new URI(value);
            if (!uri.isAbsolute() || uri.getRawFragment() != null || uri.getHost() == null || uri.getRawUserInfo() != null) {
                return false;
            }
            var scheme = uri.getScheme().toLowerCase(Locale.ROOT);
            return "https".equals(scheme)
                    || ("http".equals(scheme) && LOOPBACK.contains(uri.getHost().toLowerCase(Locale.ROOT)));
        } catch (URISyntaxException e) {
            return false;
        }
    }

    static String name(String value) {
        if (value == null) {
            return DEFAULT_NAME;
        }
        var cleaned = value.replaceAll("\\p{Cntrl}", " ").strip();
        if (cleaned.isEmpty()) {
            return DEFAULT_NAME;
        }
        return cleaned.length() > MAX_NAME_LENGTH ? cleaned.substring(0, MAX_NAME_LENGTH) : cleaned;
    }
}
