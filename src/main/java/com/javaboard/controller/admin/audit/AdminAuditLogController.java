package com.javaboard.controller.admin.audit;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.audit.AuditLogDetail;
import com.javaboard.dto.audit.AuditLogFilter;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.auditlog.AdminAuditLogReader;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.time.LocalDate;
import java.util.List;

/** Administrators' changes, newest first; rows per page come from {@code admin.page_size}. */
@AdminMenu(value = "audit-logs", label = "관리자 감사 로그", group = "감사 기록", order = 80,
        icon = "M19.5 14.25v-2.625a3.375 3.375 0 0 0-3.375-3.375h-1.5A1.125 1.125 0 0 1 13.5 7.125v-1.5a3.375 3.375 0 0 0-3.375-3.375H8.25m0 12.75h7.5m-7.5 3H12M10.5 2.25H5.625c-.621 0-1.125.504-1.125 1.125v17.25c0 .621.504 1.125 1.125 1.125h12.75c.621 0 1.125-.504 1.125-1.125V11.25a9 9 0 0 0-9-9Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class AdminAuditLogController {

    private final AdminAuditLogReader logs;

    public AdminAuditLogController(AdminAuditLogReader logs) {
        this.logs = logs;
    }

    @GetMapping(value = "/admin/audit-logs", produces = MediaType.TEXT_HTML_VALUE)
    public String list(@RequestParam(defaultValue = "1") int page, @RequestParam(required = false) String q,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       @RequestParam(required = false) String outcome, @RequestParam(required = false) String action,
                       @RequestParam(required = false) Integer hours,
                       @RequestParam(required = false) Long member, Model model) {
        return AuditLogScreen.ADMIN.show(model, page, AuditLogFilter.of(q, from, to, outcome, action, hours, member, null), logs);
    }

    /** The row's "더보기" (User-Agent, details), read only when it is opened. */
    @GetMapping(value = "/api/admin/audit-logs/{id}/details", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public List<AuditLogDetail> details(@PathVariable Long id) {
        return logs.details(id);
    }
}
