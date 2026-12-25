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
import com.javaboard.service.report.ReportedDeletion;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * A board's reports for its managers (MANAGE on the board; signed in, SecurityConfig): the list by status (미처리 first)
 * on {@code board/reports}, setting the status of what was reported, which goes to every report of the same post or
 * comment, and deleting it, which finishes them too. The buttons are sent in place (site-ui/board.js, {@link ActAnswer})
 * or, without the script, come back to the list. Other boards' reports are not shown or found here; administrators
 * handle every board on the admin reports screen.
 */
@SitePage
public class ReportHandlingController {

    private final BoardAccess access;
    private final BoardReportQueryService reports;
    private final ReportHandlingService handling;
    private final ReportedDeletion deletion;

    public ReportHandlingController(BoardAccess access, BoardReportQueryService reports, ReportHandlingService handling,
                                    ReportedDeletion deletion) {
        this.access = access;
        this.reports = reports;
        this.handling = handling;
        this.deletion = deletion;
    }

    @GetMapping("/boards/{code}/reports")
    public String list(@PathVariable String code, @RequestParam(required = false) String status,
                       @RequestParam(defaultValue = "1") int page, Authentication authentication, Model model) {
        var board = access.open(code);
        BoardAccess.require(access.permissions(authentication, board).manage(), ReportHandlingService.DENIED);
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
        flash.addFlashAttribute("reportMessage", set(code, id, status, principal, authentication));
        return back(code, list, page);
    }

    @PostMapping(value = "/boards/{code}/reports/{id}/status", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<ActAnswer> setStatusInPlace(@PathVariable String code, @PathVariable Long id,
                                                      @RequestParam ReportStatus status,
                                                      @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                                      Authentication authentication) {
        return ActAnswer.of(() -> set(code, id, status, principal, authentication));
    }

    /** 삭제 beside a report: deletes the post or comment it is about. */
    @PostMapping("/boards/{code}/reports/{id}/delete")
    public String delete(@PathVariable String code, @PathVariable Long id, @RequestParam(required = false) String list,
                         @RequestParam(defaultValue = "1") int page,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                         RedirectAttributes flash) {
        flash.addFlashAttribute("reportMessage", remove(code, id, principal, authentication));
        return back(code, list, page);
    }

    @PostMapping(value = "/boards/{code}/reports/{id}/delete", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<ActAnswer> deleteInPlace(@PathVariable String code, @PathVariable Long id,
                                                   @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                                   Authentication authentication) {
        return ActAnswer.of(() -> remove(code, id, principal, authentication));
    }

    private String set(String code, Long id, ReportStatus status, DatabaseUserPrincipal principal,
                       Authentication authentication) {
        var board = access.open(code);
        handling.setOnBoard(board, id, status, principal.getUserId(), access.permissions(authentication, board).manage());
        return status.label() + "로 바꿨습니다.";
    }

    private String remove(String code, Long id, DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.open(code);
        var deleted = deletion.delete(board, id, principal.getUserId(), access.permissions(authentication, board));
        return deleted.label() + "을 삭제하고 " + ReportStatus.DONE.label() + "로 바꿨습니다.";
    }

    private static String back(String code, String list, int page) {
        return "redirect:/boards/" + code + "/reports" + ReportStatusFilter.of(list).link(page);
    }
}
