package com.javaboard.controller.admin.maillog;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.mailrequest.MailRequestQueryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

/**
 * The 메일 요청 기록 screen: requests for verification, 본인 확인, username and password reset mails per day, the IPs
 * and usernames that asked most, and the latest requests, or all of that for one IP, username or address. The search
 * form is posted, so a typed address never lands in a URL (browser history, the web server's access log); the links
 * to an IP's or a username's records are plain GETs.
 */
@AdminMenu(value = MailRequestQueryService.MENU, label = "메일 요청 기록", group = "감사 기록", order = 84,
        icon = "M21.75 6.75v10.5a2.25 2.25 0 0 1-2.25 2.25h-15a2.25 2.25 0 0 1-2.25-2.25V6.75m19.5 0A2.25 2.25 0 0 0 19.5 4.5h-15a2.25 2.25 0 0 0-2.25 2.25m19.5 0v.243a2.25 2.25 0 0 1-1.07 1.916l-7.5 4.615a2.25 2.25 0 0 1-2.36 0L3.32 8.91a2.25 2.25 0 0 1-1.07-1.916V6.75")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class MailRequestAdminController {

    private final MailRequestQueryService requests;

    public MailRequestAdminController(MailRequestQueryService requests) {
        this.requests = requests;
    }

    @GetMapping(value = "/admin/mail-requests", produces = MediaType.TEXT_HTML_VALUE)
    public String page(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       @RequestParam(required = false) String kind, @RequestParam(required = false) String field,
                       @RequestParam(required = false) String value, Model model) {
        // A link carries an IP or a username only; an address is searched with the form.
        var linked = "email".equals(field) ? null : field;
        model.addAttribute("view", requests.view(from, to, kind, linked, linked == null ? null : value));
        return "admin/mail-requests";
    }

    @PostMapping(value = "/admin/mail-requests", produces = MediaType.TEXT_HTML_VALUE)
    public String search(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                         @RequestParam(required = false) String kind, @RequestParam(required = false) String field,
                         @RequestParam(required = false) String value, Model model) {
        model.addAttribute("view", requests.view(from, to, kind, field, value));
        return "admin/mail-requests";
    }
}
