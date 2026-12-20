package com.javaboard.controller.message;

import com.javaboard.controller.FormErrors;
import com.javaboard.controller.board.ReportForms;
import com.javaboard.controller.site.SitePage;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.dto.report.ReportForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.report.BoardReportService;
import com.javaboard.service.report.MessageReportService;
import com.javaboard.service.report.ReportReasons;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * Reporting (신고) a received message: the same form page as a post's ({@code board/report}); afterwards back to the
 * message with {@code ?reported}.
 */
@SitePage
public class MessageReportController {

    private static final String FORM = "board/report";

    private final MessageReportService reports;

    public MessageReportController(MessageReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/messages/{id}/report")
    public String form(@PathVariable Long id, @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        return show(id, principal, model, new ReportForm());
    }

    @PostMapping("/messages/{id}/report")
    public String report(@PathVariable Long id, @Valid @ModelAttribute("form") ReportForm form, BindingResult result,
                         @AuthenticationPrincipal DatabaseUserPrincipal principal, Model model) {
        if (!result.hasErrors()) {
            try {
                reports.report(principal.getUserId(), id, form);
                return "redirect:/messages/" + id + "?reported";
            } catch (BusinessException e) {
                if (!ReportForms.onForm(e)) {
                    throw e;
                }
                FormErrors.reject(result, e);
            } catch (DataIntegrityViolationException e) {
                // A double click raced its own first report, which was kept.
                FormErrors.reject(result, BoardReportService.alreadyReported(ReportTarget.MESSAGE));
            }
        }
        return show(id, principal, model, form);
    }

    private String show(Long id, DatabaseUserPrincipal principal, Model model, ReportForm form) {
        model.addAttribute("placeName", "쪽지");
        model.addAttribute("placeUrl", "/messages/inbox");
        model.addAttribute("action", "/messages/" + id + "/report");
        model.addAttribute("back", "/messages/" + id);
        model.addAttribute("target", reports.target(principal.getUserId(), id));
        model.addAttribute("other", ReportReasons.OTHER);
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", form);
        }
        return FORM;
    }
}
