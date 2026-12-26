package com.javaboard.service.mcp;

import com.javaboard.repository.mcp.McpClientRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/**
 * The AI apps members wrote with. An app registers anew for each member who connects it, so those with one name and
 * the same addresses are one app here. The address stands beside the name, which the app chose itself.
 */
@Service
public class McpWrittenApps {

    /** {@code id}: the first registration's; {@code ids}: every registration's. */
    public record App(Long id, String name, String host, List<Long> ids) {
    }

    private record Same(String name, String host) {
    }

    private final McpClientRepository clients;

    public McpWrittenApps(McpClientRepository clients) {
        this.clients = clients;
    }

    /** By name. */
    @Transactional(readOnly = true)
    public List<App> all() {
        var apps = new LinkedHashMap<Same, List<Long>>();
        for (var client : clients.findWritten()) {
            var hosts = client.documentExpiresAt() != null ? McpBlockedApps.host(client.clientId())
                    : String.join(", ", McpBlockedApps.hosts(client.clientId(), client.redirectUris(), null).stream()
                    .filter(Objects::nonNull).distinct().sorted().toList());
            apps.computeIfAbsent(new Same(client.name(), hosts), same -> new ArrayList<>()).add(client.id());
        }
        return apps.entrySet().stream().map(app -> new App(app.getValue().getFirst(), app.getKey().name(),
                app.getKey().host(), List.copyOf(app.getValue()))).toList();
    }
}
