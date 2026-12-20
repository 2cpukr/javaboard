package com.javaboard.controller.site;

import com.javaboard.security.SitePublicPages;
import java.util.List;
import com.javaboard.service.report.ReportPolicyPage;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** The report policy page, open to everyone and linked from the report form. */
@SitePage
@AnalyticsPage
public class ReportPolicyPageController implements SitePublicPages {

    private final ReportPolicyPage page;

    public ReportPolicyPageController(ReportPolicyPage page) {
        this.page = page;
    }

    @GetMapping(value = ReportPolicyPage.PATH, produces = MediaType.TEXT_HTML_VALUE)
    public String reportPolicy(Model model) {
        model.addAttribute("sections", page.sections());
        model.addAttribute("pageTitle", ReportPolicyPage.TITLE);
        return "report-policy";
    }

    /** The report policy (linked from the report form) is for everyone to read. */
    @Override
    public List<String> paths() {
        return List.of(ReportPolicyPage.PATH);
    }
}
