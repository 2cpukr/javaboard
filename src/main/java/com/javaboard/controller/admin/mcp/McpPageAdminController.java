package com.javaboard.controller.admin.mcp;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.mcp.McpStatus;
import com.javaboard.service.mcp.McpAddresses;
import com.javaboard.service.mcp.McpAdminService;
import com.javaboard.service.mcp.McpConnectionsAdmin;
import com.javaboard.service.mcp.McpSettings;
import com.javaboard.service.presence.CurrentVisitors;
import com.javaboard.service.settings.SettingLinks;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** The MCP connector screen: whether the two addresses are open, who is using it now, which boards AI
 * apps may read, a month of calls. */
@AdminMenu(value = McpAdminService.MENU, label = "AI 연결 (MCP)", group = "게시판", order = 45,
        icon = "M13.19 8.688a4.5 4.5 0 0 1 1.242 7.244l-4.5 4.5a4.5 4.5 0 0 1-6.364-6.364l1.757-1.757m13.35-.622 1.757-1.757a4.5 4.5 0 0 0-6.364-6.364l-4.5 4.5a4.5 4.5 0 0 0 1.242 7.244")
@AdminPage
public class McpPageAdminController {

    private final McpAdminService mcp;
    private final McpConnectionsAdmin connections;
    private final McpStatus status;
    private final CurrentVisitors visitors;
    private final SettingLinks settingLinks;

    public McpPageAdminController(McpAdminService mcp, McpConnectionsAdmin connections, McpStatus status,
                                  CurrentVisitors visitors, SettingLinks settingLinks) {
        this.mcp = mcp;
        this.connections = connections;
        this.status = status;
        this.visitors = visitors;
        this.settingLinks = settingLinks;
    }

    /** {@code month} is {@code yyyy-MM} (this month by default). */
    @GetMapping(value = "/admin/mcp", produces = MediaType.TEXT_HTML_VALUE)
    public String mcpPage(@RequestParam(required = false) String month, Model model) {
        model.addAttribute("guestEnabled", mcp.guestEnabled());
        model.addAttribute("memberEnabled", mcp.memberEnabled());
        model.addAttribute("memberWriteEnabled", mcp.memberWriteEnabled());
        model.addAttribute("guestPath", McpAddresses.GUEST_PATH);
        model.addAttribute("memberPath", McpAddresses.MEMBER_PATH);
        model.addAttribute("settingGroup", McpSettings.GROUP);
        model.addAttribute("settingTab", settingLinks.tab(McpSettings.GUEST_KEY));
        model.addAttribute("rateLimitGroup", com.javaboard.service.settings.SettingGroups.RATE_LIMIT);
        model.addAttribute("mcpStatus", status.now());
        model.addAttribute("activeMinutes", visitors.window().toMinutes());
        model.addAttribute("boards", mcp.boards());
        model.addAttribute("calls", mcp.calls(mcp.month(month)));
        model.addAttribute("top", McpAdminService.TOP);
        model.addAttribute("connections", mcp.memberEnabled() ? connections.recent() : List.of());
        model.addAttribute("connectionsShown", McpConnectionsAdmin.SHOWN);
        return "admin/mcp";
    }
}
