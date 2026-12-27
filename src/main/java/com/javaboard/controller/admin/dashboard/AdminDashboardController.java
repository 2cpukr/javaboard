package com.javaboard.controller.admin.dashboard;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.analytics.VisitStatsView;
import com.javaboard.dto.common.StackedChart;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.admin.dashboard.AdminTodos;
import com.javaboard.service.admin.dashboard.SiteActivity;
import com.javaboard.service.admin.menu.AdminDoors;
import com.javaboard.service.auditlog.AdminAuditLogReader;
import com.javaboard.service.auditlog.SecurityAuditLogReader;
import com.javaboard.service.analytics.VisitStatsQueryService;
import com.javaboard.service.mcp.McpStatus;
import com.javaboard.service.mcp.McpAdminService;
import com.javaboard.service.online.CurrentVisitorList;
import com.javaboard.service.presence.CurrentVisitors;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Admin landing page shown after login, open to every administrator: what waits for them ({@link AdminTodos}), the site
 * summary ({@link SiteActivity}), the visitors of the last {@value #CHART_DAYS} days for those who may open the visitor
 * statistics, who is on the site now (current visitors and the members among them, read in one query, and MCP callers
 * for those who may open that menu), the most recent admin audit logs for those who may open that menu, and the last
 * day's sign-ins and refused requests for those who may open the security log.
 */
@AdminMenu(value = "dashboard", label = "대시보드", everyAdmin = true, order = 0,
        icon = "m2.25 12 8.954-8.955c.44-.439 1.152-.439 1.591 0L21.75 12M4.5 9.75v10.125c0 .621.504 1.125 1.125 1.125H9.75v-4.875c0-.621.504-1.125 1.125-1.125h2.25c.621 0 1.125.504 1.125 1.125V21h4.125c.621 0 1.125-.504 1.125-1.125V9.75M8.25 21h8.25")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class AdminDashboardController {

    static final int RECENT_LOG_COUNT = 5;
    static final int CHART_DAYS = 14;
    static final Duration RECENT_WINDOW = Duration.ofHours(24);

    private final VisitStatsQueryService visitStats;
    private final AdminAuditLogReader auditLogs;
    private final SecurityAuditLogReader securityLogs;
    private final AdminMenuAccess menuAccess;
    private final CurrentVisitors visitors;
    private final McpStatus mcpStatus;
    private final SiteActivity activity;
    private final CurrentVisitorList visitorList;
    private final AdminDoors doors;
    private final AdminTodos todos;

    public AdminDashboardController(VisitStatsQueryService visitStats, AdminAuditLogReader auditLogs,
                                    SecurityAuditLogReader securityLogs, AdminMenuAccess menuAccess,
                                    CurrentVisitors visitors, McpStatus mcpStatus, SiteActivity activity,
                                    CurrentVisitorList visitorList, AdminDoors doors,
                                    AdminTodos todos) {
        this.todos = todos;
        this.doors = doors;
        this.visitorList = visitorList;
        this.activity = activity;
        this.visitStats = visitStats;
        this.auditLogs = auditLogs;
        this.securityLogs = securityLogs;
        this.menuAccess = menuAccess;
        this.visitors = visitors;
        this.mcpStatus = mcpStatus;
    }

    /**
     * The admin area's own address ({@code /admin}, or {@code /<secret>/admin}) opens the dashboard; a visitor not
     * signed in is sent to the admin sign-in page first, as on every admin page.
     */
    @GetMapping({"/admin", "/admin/"})
    public String home() {
        return "redirect:/admin/dashboard";
    }

    @GetMapping(value = "/admin/dashboard", produces = MediaType.TEXT_HTML_VALUE)
    public String dashboard(Model model) {
        var door = doors.current();
        var first = doors.firstMenu(door);
        if (door.isPresent() && first.isPresent()) {
            return "redirect:/admin/" + first.get(); // a module door opens at its first menu
        }
        if (door.isEmpty() && first.isEmpty()) {
            // An administrator with menus only at a module door (a shop manager) is sent there.
            var elsewhere = doors.switches().stream().findFirst();
            if (elsewhere.isPresent()) {
                return "redirect:" + elsewhere.get().href();
            }
        }
        model.addAttribute("noMenus", first.isEmpty());
        model.addAttribute("visitorCounts", visitorList.counts());
        model.addAttribute("visitorKinds", CurrentVisitorList.Kind.values());
        model.addAttribute("visitorMinutes", visitors.window().toMinutes());
        model.addAttribute("activity", activity.now());
        if (door.isPresent()) {
            return "admin/dashboard"; // no menu of this door: the page says there is none
        }
        model.addAttribute("todos", todos.now());
        boolean audit = menuAccess.canRead("audit-logs");
        boolean security = menuAccess.canRead("security-logs");
        boolean mcp = menuAccess.canRead(McpAdminService.MENU);
        model.addAttribute("showOnline", menuAccess.canRead(CurrentVisitorList.MENU));
        model.addAttribute("showMcp", mcp);
        if (mcp) {
            model.addAttribute("mcpStatus", mcpStatus.now());
        }
        model.addAttribute("showAudit", audit);
        model.addAttribute("showSecurity", security);
        boolean visits = menuAccess.canRead("visit-stats");
        model.addAttribute("showVisits", visits);
        if (visits) {
            model.addAttribute("visitChart", visitChart(visitStats.lastDays(CHART_DAYS)));
        }
        if (audit) {
            model.addAttribute("recentLogs", auditLogs.findRecent(RECENT_LOG_COUNT));
        }
        if (security) {
            var since = Instant.now().minus(RECENT_WINDOW);
            var counts = securityLogs.countSince(since);
            model.addAttribute("recentSuccessCount", counts.successes());
            model.addAttribute("recentFailureCount", counts.failures());
        }
        return "admin/dashboard";
    }

    /** Visitors, the members among them at the foot. */
    private static StackedChart visitChart(List<VisitStatsView.Row> rows) {
        var days = rows.stream().map(row -> new StackedChart.Day(row.label(), "%s 방문자 %,d명, 회원 %,d명"
                .formatted(row.label(), row.visitors(), row.members()), row.visitors(), row.members())).toList();
        return StackedChart.of(days, 1, "%,d"::formatted, 2);
    }
}
