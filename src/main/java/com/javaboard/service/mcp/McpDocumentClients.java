package com.javaboard.service.mcp;

import com.javaboard.domain.mcp.McpClient;
import com.javaboard.repository.mcp.McpClientRepository;
import com.javaboard.security.WindowedCounter;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * AI apps known by a client ID metadata document (CIMD) instead of registering: the app's {@code client_id} is the
 * https address of its JSON document, read here when the app first comes and again once the copy kept in
 * {@code mcp_clients} expires ({@code Cache-Control: max-age} within {@value #MIN_KEEP_MINUTES} minutes to
 * {@value #MAX_KEEP_HOURS} hours, an hour when not sent; a copy whose new read fails is kept meanwhile). The document's
 * {@code client_id} must be its address exactly, with a name, and redirect addresses as registered apps may have
 * ({@link McpClientService#allowedRedirect}); only public clients ({@code token_endpoint_auth_method} none). New
 * documents count against the registrations an address may make an hour, and once {@value #FAILED_PER_HOUR} reads for an
 * address failed within an hour nothing more is read for it (copies already kept go on working).
 */
@Service
public class McpDocumentClients implements AppliedLimits {

    static final int MIN_KEEP_MINUTES = 5;
    static final int MAX_KEEP_HOURS = 24;
    static final int FAILED_PER_HOUR = 20;
    private static final int MAX_ADDRESSES = 10_000;
    private static final Duration DEFAULT_KEEP = Duration.ofHours(1);
    private static final Logger log = LoggerFactory.getLogger(McpDocumentClients.class);

    private record Read(String name, List<String> redirectUris, Instant expiresAt) {
    }

    private final McpClientRepository clients;
    private final McpClientDocuments documents;
    /** Failed reads by the address that asked, this hour. */
    private final WindowedCounter failures = new WindowedCounter(Duration.ofHours(1), MAX_ADDRESSES, Clock.systemUTC());
    private final JsonMapper json = JsonMapper.builder().build();

    public McpDocumentClients(McpClientRepository clients, McpClientDocuments documents) {
        this.clients = clients;
        this.documents = documents;
    }

    @Override
    public List<AppliedLimit> appliedLimits() {
        return List.of(AppliedLimit.fixed(211, "MCP", "AI 앱 정보 읽기 실패", AppliedLimit.PER_ADDRESS,
                AppliedLimit.most("1시간", FAILED_PER_HOUR, "번"), AppliedLimit.UNTIL_THE_PERIOD_ENDS));
    }

    /** The app whose document is at {@code clientId}; empty when the address or the document is not acceptable. */
    public Optional<McpClient> find(String clientId, String ipAddress) {
        var address = McpClientDocuments.checkedAddress(clientId);
        if (address.isEmpty()) {
            return Optional.empty();
        }
        var kept = clients.findByClientId(clientId);
        var now = Instant.now();
        if (kept.isPresent() && kept.get().getDocumentExpiresAt() != null && now.isBefore(kept.get().getDocumentExpiresAt())) {
            return kept;
        }
        if (kept.isEmpty() && clients.countByIpAddressAndCreatedAtAfter(ipAddress, now.minus(Duration.ofHours(1)))
                >= McpClientService.PER_HOUR) {
            return Optional.empty();
        }
        Optional<Read> read = failures.count(ipAddress) >= FAILED_PER_HOUR ? Optional.empty()
                : documents.read(address.get()).flatMap(document -> parse(clientId, document, now));
        if (read.isEmpty()) {
            failures.increment(ipAddress);
            if (kept.isPresent() && kept.get().getDocumentExpiresAt() != null) {
                log.info("Could not read the AI app document {} again; using the copy kept", clientId);
                return kept;
            }
            log.info("Refused the AI app document {}", clientId);
            return Optional.empty();
        }
        var found = read.get();
        if (kept.isPresent()) {
            var client = kept.get();
            if (client.getDocumentExpiresAt() == null) {
                return Optional.empty(); // a registered app's id never becomes a document's
            }
            client.documentRead(found.name(), found.redirectUris(), found.expiresAt());
            return Optional.of(clients.save(client));
        }
        try {
            return Optional.of(clients.save(McpClient.fromDocument(clientId, found.name(), found.redirectUris(),
                    ipAddress, found.expiresAt())));
        } catch (DataIntegrityViolationException sameMoment) {
            return clients.findByClientId(clientId);
        }
    }

    private Optional<Read> parse(String clientId, McpClientDocuments.Document document, Instant now) {
        JsonNode metadata;
        try {
            metadata = json.readTree(document.json());
        } catch (JacksonException malformed) {
            return Optional.empty();
        }
        if (metadata == null || !metadata.isObject() || !clientId.equals(text(metadata, "client_id"))) {
            return Optional.empty();
        }
        var name = text(metadata, "client_name");
        var method = text(metadata, "token_endpoint_auth_method");
        if (name == null || name.isBlank() || (method != null && !"none".equals(method))) {
            return Optional.empty();
        }
        var redirects = new ArrayList<String>();
        var given = metadata.get("redirect_uris");
        if (given == null || !given.isArray()) {
            return Optional.empty();
        }
        for (var uri : given) {
            redirects.add(uri.isString() ? uri.asString() : null);
        }
        if (redirects.isEmpty() || redirects.size() > McpClientService.MAX_REDIRECTS
                || !redirects.stream().allMatch(McpClientService::allowedRedirect)) {
            return Optional.empty();
        }
        var keep = document.maxAge().orElse(DEFAULT_KEEP);
        if (keep.compareTo(Duration.ofMinutes(MIN_KEEP_MINUTES)) < 0) {
            keep = Duration.ofMinutes(MIN_KEEP_MINUTES);
        } else if (keep.compareTo(Duration.ofHours(MAX_KEEP_HOURS)) > 0) {
            keep = Duration.ofHours(MAX_KEEP_HOURS);
        }
        return Optional.of(new Read(McpClientService.name(name), List.copyOf(redirects), now.plus(keep)));
    }

    private static String text(JsonNode node, String field) {
        var value = node.get(field);
        return value != null && value.isString() ? value.asString() : null;
    }
}
