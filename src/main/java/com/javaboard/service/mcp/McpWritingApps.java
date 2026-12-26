package com.javaboard.service.mcp;

import com.javaboard.domain.mcp.McpClient;
import com.javaboard.repository.mcp.McpClientRepository;
import com.javaboard.service.settings.HostList;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * AI apps members may let write ({@link McpSettings#WRITE_APPS_KEY}). An app is one of a listed site when that site
 * publishes its document, or when every address it may be sent back to is there: an app says its own name, and may
 * register a well-known address beside its own. Asked when a member connects and on every call of an app that may
 * write, so an app taken off the list stops at once; nothing is read while writing is closed or any app may.
 */
@Component
public class McpWritingApps {

    private final McpSettings settings;
    private final McpClientRepository clients;

    public McpWritingApps(McpSettings settings, McpClientRepository clients) {
        this.settings = settings;
        this.clients = clients;
    }

    /** Whether a member connecting this app may let it write now. */
    public boolean mayWrite(McpClient client) {
        return settings.memberWriteEnabled() && listed(client.getClientId(), String.join("\n", client.getRedirectUris()),
                client.getDocumentExpiresAt());
    }

    /** For a call with a token that may write: {@code clientRowId} is the app the sign-in was for. */
    public boolean mayWrite(Long clientRowId) {
        if (clientRowId == null || !settings.memberWriteEnabled()) {
            return false;
        }
        return settings.writeApps().isEmpty() || clients.findAddressesById(clientRowId)
                .map(app -> listed(app.clientId(), app.redirectUris(), app.documentExpiresAt())).orElse(false);
    }

    private boolean listed(String clientId, String redirectUris, Instant documentExpiresAt) {
        var sites = settings.writeApps();
        return sites.isEmpty() || (documentExpiresAt != null && HostList.covers(sites, McpBlockedApps.host(clientId)))
                || McpBlockedApps.hosts(clientId, redirectUris, null).stream().allMatch(host -> HostList.covers(sites, host));
    }
}
