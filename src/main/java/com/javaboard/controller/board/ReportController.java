package com.javaboard.controller.board;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.dto.report.ReportForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.report.BoardReportService;
import com.javaboard.service.report.ReportReasons;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Reporting (신고) a post or a comment, for signed-in members only (SecurityConfig): one form page
 * ({@code board/report}) with the reasons and a text box. After a report the member goes back to the post (or the
 * comment) with {@code reportMessage}; a refused form shows again with what was typed.
 */
@SitePage
public class ReportController {

    private static final String FORM = "board/report";
    private static final String DONE = "신고했습니다. 관리자가 확인합니다.";

    private final BoardAccess access;
    private final BoardReportService reports;

    public ReportController(BoardAccess access, BoardReportService reports) {
        this.access = access;
        this.reports = reports;
    }

    @GetMapping("/boards/{code}/{id}/report")
    public String articleForm(@PathVariable String code, @PathVariable Long id,
                              @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                              Model model) {
        return form(code, id, null, principal, authentication, model, new ReportForm());
    }

    @GetMapping("/boards/{code}/{id}/comments/{commentId}/report")
    public String commentForm(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                              @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                              Model model) {
        return form(code, id, commentId, principal, authentication, model, new ReportForm());
    }

    @PostMapping("/boards/{code}/{id}/report")
    public String reportArticle(@PathVariable String code, @PathVariable Long id, @Valid @ModelAttribute("form") ReportForm form,
                                BindingResult result, @AuthenticationPrincipal DatabaseUserPrincipal principal,
                                Authentication authentication, Model model, RedirectAttributes flash) {
        return submit(code, id, null, form, result, principal, authentication, model, flash);
    }

    @PostMapping("/boards/{code}/{id}/comments/{commentId}/report")
    public String reportComment(@PathVariable String code, @PathVariable Long id, @PathVariable Long commentId,
                                @Valid @ModelAttribute("form") ReportForm form, BindingResult result,
                                @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication,
                                Model model, RedirectAttributes flash) {
        return submit(code, id, commentId, form, result, principal, authentication, model, flash);
    }

    private String submit(String code, Long id, Long commentId, ReportForm form, BindingResult result,
                          DatabaseUserPrincipal principal, Authentication authentication, Model model,
                          RedirectAttributes flash) {
        if (!result.hasErrors()) {
            var board = access.open(code);
            try {
                reports.report(board, id, commentId, principal.getUserId(), form, access.permissions(authentication, board));
                flash.addFlashAttribute("reportMessage", DONE);
                flash.addFlashAttribute("reportedComment", commentId);
                return "redirect:" + reported(board.getCode(), id, commentId);
            } catch (BusinessException e) {
                boolean onForm = ReportForms.onForm(e);
                if (!onForm) {
                    throw e;
                }
                FormErrors.reject(result, e);
            } catch (DataIntegrityViolationException e) {
                // A double click raced its own first report, which was kept.
                FormErrors.reject(result, BoardReportService.alreadyReported(
                        commentId == null ? ReportTarget.ARTICLE : ReportTarget.COMMENT));
            }
        }
        return form(code, id, commentId, principal, authentication, model, form);
    }

    private static String reported(String code, Long id, Long commentId) {
        return commentId == null ? PostLinks.post(code, id) : PostLinks.comment(code, id, commentId);
    }

    private String form(String code, Long id, Long commentId, DatabaseUserPrincipal principal, Authentication authentication,
                        Model model, ReportForm form) {
        var board = access.open(code);
        var post = BoardPages.postPath(board.getCode(), id);
        model.addAttribute("board", BoardSummary.of(board));
        model.addAttribute("placeName", board.getName());
        model.addAttribute("placeUrl", "/boards/" + board.getCode());
        model.addAttribute("action", commentId == null ? post + "/report" : post + "/comments/" + commentId + "/report");
        model.addAttribute("back", reported(board.getCode(), id, commentId));
        model.addAttribute("target", reports.target(board, id, commentId, principal.getUserId(),
                access.permissions(authentication, board)));
        model.addAttribute("other", ReportReasons.OTHER);
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", form);
        }
        return FORM;
    }
}
