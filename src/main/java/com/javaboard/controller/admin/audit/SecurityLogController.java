package com.javaboard.controller.admin.audit;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.audit.AuditLogDetail;
import com.javaboard.dto.audit.AuditLogFilter;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.auditlog.SecurityAuditLogReader;
import com.javaboard.service.member.LogPersonalViewService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.time.LocalDate;
import java.util.List;

/** Sign-ins and refused requests, newest first; rows per page come from {@code admin.page_size}. */
@AdminMenu(value = "security-logs", label = "보안 로그", group = "감사 기록", order = 83,
        icon = "M9 12.75 11.25 15 15 9.75m-3-7.036A11.959 11.959 0 0 1 3.598 6 11.99 11.99 0 0 0 3 9.749c0 5.592 3.824 10.29 9 11.623 5.176-1.332 9-6.03 9-11.622 0-1.31-.21-2.571-.598-3.751h-.152c-3.196 0-6.1-1.248-8.25-3.285Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class SecurityLogController {

    private final SecurityAuditLogReader logs;
    private final LogPersonalViewService personal;

    public SecurityLogController(SecurityAuditLogReader logs, LogPersonalViewService personal) {
        this.logs = logs;
        this.personal = personal;
    }

    @GetMapping(value = "/admin/security-logs", produces = MediaType.TEXT_HTML_VALUE)
    public String list(@RequestParam(defaultValue = "1") int page, @RequestParam(required = false) String q,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       @RequestParam(required = false) String outcome, @RequestParam(required = false) String action,
                       @RequestParam(required = false) Integer hours,
                       @RequestParam(required = false) Long member, @RequestParam(required = false) Long same,
                       Model model) {
        return AuditLogScreen.SECURITY.show(model, page, AuditLogFilter.of(q, from, to, outcome, action, hours, member, same), logs);
    }

    /** The row's "더보기" (User-Agent, details), read only when it is opened. */
    @GetMapping(value = "/api/admin/security-logs/{id}/details", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public List<AuditLogDetail> details(@PathVariable Long id) {
        return logs.details(id);
    }

    /** The row's "개인정보 보기": its username and IP whole, audited and limited. */
    @PostMapping(value = "/api/admin/security-logs/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public LogPersonal personal(@PathVariable Long id) {
        return personal.show("security-logs", id, logs::personal);
    }
}
