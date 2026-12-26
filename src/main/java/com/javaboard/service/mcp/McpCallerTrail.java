package com.javaboard.service.mcp;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.repository.mcp.McpUsageRepository;
import com.javaboard.service.address.AddressTrail;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** A visitor address's calls to the MCP connector. They are counted by the month, so the first month is whole. */
@Component
@Order(90)
public class McpCallerTrail implements AddressTrail {

    private final McpAdminService mcp;
    private final McpUsageRepository usage;
    private final StorageTimeZone storageTimeZone;

    public McpCallerTrail(McpAdminService mcp, McpUsageRepository usage, StorageTimeZone storageTimeZone) {
        this.mcp = mcp;
        this.usage = usage;
        this.storageTimeZone = storageTimeZone;
    }

    @Override
    public String log() {
        return McpAdminService.MENU;
    }

    @Override
    public String menu() {
        return McpAdminService.MENU;
    }

    @Override
    public Optional<String> address(long id) {
        return mcp.callerPersonal(id).map(LogPersonal::ip);
    }

    @Override
    public List<Part> parts(String address, Instant since) {
        var month = LocalDate.ofInstant(since, storageTimeZone.zone()).withDayOfMonth(1);
        var calls = usage.callsOf(address, month);
        return calls.count() == 0 ? List.of() : List.of(new Part("AI 연결 (MCP)", calls.count(), calls.first(), calls.last(),
                "AI가 부른 횟수 (" + month + "부터)", "/admin/" + McpAdminService.MENU, List.of(), List.of(), Set.of()));
    }
}
