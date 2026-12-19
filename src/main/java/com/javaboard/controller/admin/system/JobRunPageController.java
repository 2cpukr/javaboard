package com.javaboard.controller.admin.system;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.system.JobRunQueryService;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The results of scheduled jobs: every run, the failed ones, or the jobs that did not run when due (read only). */
@AdminMenu(value = JobRunQueryService.MENU, label = "정기 작업 결과", group = "관리자", order = 74,
        icon = "M12 6v6h4.5m4.5 0a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z")
@AdminPage
public class JobRunPageController {

    static final String FAILED = "failed";
    static final String MISSED = "missed";

    private final JobRunQueryService jobRuns;

    public JobRunPageController(JobRunQueryService jobRuns) {
        this.jobRuns = jobRuns;
    }

    /** {@code view}: {@value #FAILED} for failed runs, {@value #MISSED} for jobs that did not run, else every run. */
    @GetMapping(value = "/admin/job-runs", produces = MediaType.TEXT_HTML_VALUE)
    public String jobRunsPage(@RequestParam(required = false) String view, @RequestParam(defaultValue = "1") int page,
                              Model model) {
        var shown = FAILED.equals(view) || MISSED.equals(view) ? view : "all";
        model.addAttribute("view", shown);
        if (MISSED.equals(shown)) {
            AdminListPage.show(model, "missed", page, jobRuns::missed);
        } else {
            AdminListPage.show(model, "runs", page, number -> jobRuns.runs(FAILED.equals(shown), number));
        }
        model.addAttribute("listUrl", "all".equals(shown) ? "/admin/job-runs" : "/admin/job-runs?view=" + shown);
        return "admin/job-runs";
    }
}
