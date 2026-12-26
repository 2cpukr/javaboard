package com.javaboard.controller.admin.audit;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.audit.AuditLogDetail;
import com.javaboard.dto.audit.AuditLogFilter;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.auditlog.MemberAuditLogReader;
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

/** Members' own account actions, newest first; rows per page come from {@code admin.page_size}. */
@AdminMenu(value = "member-audit-logs", label = "회원 감사 로그", group = "감사 기록", order = 81,
        icon = "M15 9h3.75M15 12h3.75M15 15h3.75M4.5 19.5h15a2.25 2.25 0 0 0 2.25-2.25V6.75A2.25 2.25 0 0 0 19.5 4.5h-15a2.25 2.25 0 0 0-2.25 2.25v10.5A2.25 2.25 0 0 0 4.5 19.5Zm6-10.125a1.875 1.875 0 1 1-3.75 0 1.875 1.875 0 0 1 3.75 0Zm1.294 6.336a6.721 6.721 0 0 1-3.17.789 6.721 6.721 0 0 1-3.168-.789 3.376 3.376 0 0 1 6.338 0Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class MemberAuditLogController {

    private final MemberAuditLogReader logs;
    private final LogPersonalViewService personal;

    public MemberAuditLogController(MemberAuditLogReader logs, LogPersonalViewService personal) {
        this.logs = logs;
        this.personal = personal;
    }

    @GetMapping(value = "/admin/member-audit-logs", produces = MediaType.TEXT_HTML_VALUE)
    public String list(@RequestParam(defaultValue = "1") int page, @RequestParam(required = false) String q,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       @RequestParam(required = false) String outcome, @RequestParam(required = false) String action,
                       @RequestParam(required = false) Integer hours,
                       @RequestParam(required = false) Long member, @RequestParam(required = false) Long same,
                       Model model) {
        return AuditLogScreen.MEMBER.show(model, page, AuditLogFilter.of(q, from, to, outcome, action, hours, member, same), logs);
    }

    /** The row's "더보기" (User-Agent, details), read only when it is opened. */
    @GetMapping(value = "/api/admin/member-audit-logs/{id}/details", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public List<AuditLogDetail> details(@PathVariable Long id) {
        return logs.details(id);
    }

    /** The row's "개인정보 보기": its username and IP whole, audited and limited. */
    @PostMapping(value = "/api/admin/member-audit-logs/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public LogPersonal personal(@PathVariable Long id) {
        return personal.show("member-audit-logs", id, logs::personal);
    }
}
