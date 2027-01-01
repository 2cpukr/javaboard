package com.javaboard.service.mcp;

import com.javaboard.dto.member.LogPersonal;
import com.javaboard.service.block.RecordedAddress;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Blocking a visitor address that calls the MCP connector, by its row of the month's calls. */
@Component
public class McpCallerAddress implements RecordedAddress {

    private final McpAdminService mcp;

    public McpCallerAddress(McpAdminService mcp) {
        this.mcp = mcp;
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
    public String reason(long id) {
        return "AI 연결(MCP) 비회원 호출";
    }
}
