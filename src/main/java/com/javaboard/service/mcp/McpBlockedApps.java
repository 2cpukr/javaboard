package com.javaboard.service.mcp;

import com.javaboard.domain.mcp.McpClient;
import com.javaboard.repository.mcp.McpClientRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * AI apps an administrator blocked ({@link McpSettings#BLOCKED_APPS_KEY}): an app is known by the addresses it returns
 * to and, for an app with a client ID metadata document, the document's address. A blocked app gets no new tokens and
 * an app already connected is refused on its next call; with no blocked app nothing is read.
 */
@Component
public class McpBlockedApps {

    private final McpSettings settings;
    private final McpClientRepository clients;

    public McpBlockedApps(McpSettings settings, McpClientRepository clients) {
        this.settings = settings;
        this.clients = clients;
    }

    public boolean blocks(McpClient client) {
        return settings.blocksAnyApp() && settings.blocksApp(hosts(client.getClientId(),
                String.join("\n", client.getRedirectUris()), client.getDocumentExpiresAt()));
    }

    /** For a call with an AI app's token: {@code clientRowId} is the app the sign-in was for. */
    public boolean blocks(Long clientRowId) {
        if (clientRowId == null || !settings.blocksAnyApp()) {
            return false;
        }
        return clients.findAddressesById(clientRowId)
                .map(app -> settings.blocksApp(hosts(app.clientId(), app.redirectUris(), app.documentExpiresAt())))
                .orElse(false);
    }

    private static List<String> hosts(String clientId, String redirectUris, Instant documentExpiresAt) {
        var hosts = new ArrayList<String>();
        for (var uri : redirectUris.split("\n")) {
            hosts.add(host(uri));
        }
        if (documentExpiresAt != null) {
            hosts.add(host(clientId));
        }
        return hosts;
    }

    private static String host(String uri) {
        try {
            return UriComponentsBuilder.fromUriString(uri).build().getHost();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
