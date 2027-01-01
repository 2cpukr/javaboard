package com.javaboard.controller.admin.maillog;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.mailrequest.MailRequestStatsService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

/**
 * The 메일 요청 통계 screen: requests for verification, 본인 확인, username and password reset mails per day, and the IPs
 * and usernames that asked most, each with a link to its records ({@link MailRequestAdminController}).
 */
@AdminMenu(value = MailRequestStatsService.MENU, label = "메일 요청 통계", group = "감사 기록", order = 84,
        icon = "M21.75 6.75v10.5a2.25 2.25 0 0 1-2.25 2.25h-15a2.25 2.25 0 0 1-2.25-2.25V6.75m19.5 0A2.25 2.25 0 0 0 19.5 4.5h-15a2.25 2.25 0 0 0-2.25 2.25m19.5 0v.243a2.25 2.25 0 0 1-1.07 1.916l-7.5 4.615a2.25 2.25 0 0 1-2.36 0L3.32 8.91a2.25 2.25 0 0 1-1.07-1.916V6.75")
@AdminPage
public class MailRequestStatsController {

    private final MailRequestStatsService stats;

    public MailRequestStatsController(MailRequestStatsService stats) {
        this.stats = stats;
    }

    @GetMapping(value = "/admin/mail-request-stats", produces = MediaType.TEXT_HTML_VALUE)
    public String page(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       @RequestParam(required = false) String kind, Model model) {
        model.addAttribute("view", stats.view(from, to, kind));
        return "admin/mail-request-stats";
    }
}
