package com.javaboard.controller.admin.report;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.domain.report.ReportStatus;
import com.javaboard.dto.report.ReportStatusFilter;
import com.javaboard.service.report.BoardReportQueryService;
import com.javaboard.service.report.ReportReasons;
import com.javaboard.service.report.ReportRules;
import com.javaboard.service.report.ReportedAddresses;
import com.javaboard.service.member.LogPersonalViewService;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.dto.report.ReportedTargetView;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * The reports screen: where members may report (boards and received messages, each a link to its setting), the reasons members pick from (saved through the API) and the reports, newest first, by status
 * (not handled yet first) with a way to set each one's status ({@code ReportStatusAdminController}).
 */
@AdminMenu(value = BoardReportQueryService.MENU, label = "신고 관리", group = "차단", order = 24,
        icon = "M3 3v1.5M3 21v-6m0 0 2.77-.693a9 9 0 0 1 6.208.682l.108.054a9 9 0 0 0 6.086.71l3.114-.732a48.524 48.524 0 0 1-.005-10.499l-3.11.732a9 9 0 0 1-6.085-.711l-.108-.054a9 9 0 0 0-6.208-.682L3 4.5M3 15V4.5")
@AdminPage
public class ReportPageAdminController {

    private final BoardReportQueryService reports;
    private final ReportReasons reasons;
    private final ReportRules rules;
    private final ReportedAddresses addresses;
    private final LogPersonalViewService personal;

    public ReportPageAdminController(BoardReportQueryService reports, ReportReasons reasons, ReportRules rules,
                                     ReportedAddresses addresses, LogPersonalViewService personal) {
        this.addresses = addresses;
        this.personal = personal;
        this.reports = reports;
        this.reasons = reasons;
        this.rules = rules;
    }

    /** {@code board} filters by board, {@code status} by status (default: not handled yet); {@code page} is 1-based. */
    @GetMapping(value = "/admin/reports", produces = MediaType.TEXT_HTML_VALUE)
    public String reportsPage(@RequestParam(required = false) Long board, @RequestParam(required = false) String status,
                              @RequestParam(defaultValue = "1") int page, Model model) {
        var filter = ReportStatusFilter.of(status);
        AdminListPage.show(model, "reports", page, number -> {
            var found = reports.page(board, filter.status(), number);
            model.addAttribute("addresses", addresses.of(found.map(ReportedTargetView::id).getContent()));
            return found;
        });
        model.addAttribute("filter", filter);
        model.addAttribute("statusCounts", reports.statusCounts(board));
        model.addAttribute("statuses", ReportStatus.values());
        model.addAttribute("boards", reports.boards());
        model.addAttribute("boardId", board);
        model.addAttribute("reportingBoards", reports.reportingBoards());
        model.addAttribute("adCheckedBoards", reports.adCheckedBoards());
        model.addAttribute("messageReports", rules.messages());
        model.addAttribute("reasons", String.join("\n", reasons.list()));
        model.addAttribute("reasonCount", reasons.list().size());
        model.addAttribute("maxReasons", ReportReasons.MAX_REASONS);
        model.addAttribute("other", ReportReasons.OTHER);
        return "admin/reports";
    }

    /** "개인정보 보기" on a row: the IP address its post or comment was written from whole, audited and limited. */
    @PostMapping(value = "/api/admin/reports/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public LogPersonal personal(@PathVariable Long id) {
        return personal.show("reports", id, addresses::personal);
    }
}
