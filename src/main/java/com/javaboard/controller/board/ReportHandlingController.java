package com.javaboard.controller.board;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.report.ReportStatus;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.report.ReportStatusFilter;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.report.BoardReportQueryService;
import com.javaboard.service.report.ReportHandlingService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * A board's reports for its managers (MANAGE on the board; signed in, SecurityConfig): the list by status (미처리 first)
 * on {@code board/reports}, and setting a report's status, which goes to every report of the same post or comment.
 * Other boards' reports are not shown or found here; administrators handle every board on the admin reports screen.
 */
@SitePage
public class ReportHandlingController {

    private static final String DENIED = "게시판 관리자만 신고를 처리할 수 있습니다.";

    private final BoardAccess access;
    private final BoardReportQueryService reports;
    private final ReportHandlingService handling;

    public ReportHandlingController(BoardAccess access, BoardReportQueryService reports, ReportHandlingService handling) {
        this.access = access;
        this.reports = reports;
        this.handling = handling;
    }

    @GetMapping("/boards/{code}/reports")
    public String list(@PathVariable String code, @RequestParam(required = false) String status,
                       @RequestParam(defaultValue = "1") int page, Authentication authentication, Model model) {
        var board = access.open(code);
        BoardAccess.require(access.permissions(authentication, board).manage(), DENIED);
        var filter = ReportStatusFilter.of(status);
        AdminListPage.show(model, "reports", page, number -> reports.page(board.getId(), filter.status(), number));
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("filter", filter);
        model.addAttribute("statusCounts", reports.statusCounts(board.getId()));
        model.addAttribute("statuses", ReportStatus.values());
        return "board/reports";
    }

    /** {@code list} and {@code page}: the list to go back to (its status filter and page). */
    @PostMapping("/boards/{code}/reports/{id}/status")
    public String setStatus(@PathVariable String code, @PathVariable Long id, @RequestParam ReportStatus status,
                            @RequestParam(required = false) String list, @RequestParam(defaultValue = "1") int page,
                            @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                            RedirectAttributes flash) {
        var board = access.open(code);
        int changed = handling.setOnBoard(board, id, status, principal.getUserId(),
                access.permissions(authentication, board).manage());
        flash.addFlashAttribute("reportMessage", "신고 " + changed + "건을 '" + status.label() + "'(으)로 바꿨습니다.");
        return "redirect:/boards/" + board.getCode() + "/reports" + ReportStatusFilter.of(list).link(page);
    }
}
