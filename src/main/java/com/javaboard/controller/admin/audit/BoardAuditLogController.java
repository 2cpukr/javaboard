package com.javaboard.controller.admin.audit;

import com.javaboard.controller.admin.AdminPage;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.dto.audit.AuditLogDetail;
import com.javaboard.dto.audit.AuditLogFilter;
import com.javaboard.dto.member.LogPersonal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.auditlog.BoardAuditLogReader;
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

/** Members' posts and comments on boards, newest first; rows per page come from {@code admin.page_size}. */
@AdminMenu(value = "board-audit-logs", label = "게시판 감사 로그", group = "감사 기록", order = 82,
        icon = "M7.5 8.25h9m-9 3H12m-9.75 1.51c0 1.6 1.123 2.994 2.707 3.227 1.129.166 2.27.293 3.423.379.35.026.67.21.865.501L12 21l2.755-4.133a1.14 1.14 0 0 1 .865-.501 48.172 48.172 0 0 0 3.423-.379c1.584-.233 2.707-1.626 2.707-3.228V6.741c0-1.602-1.123-2.995-2.707-3.228A48.394 48.394 0 0 0 12 3c-2.392 0-4.744.175-7.043.513C3.373 3.746 2.25 5.14 2.25 6.741v6.018Z")
@AdminPage
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
public class BoardAuditLogController {

    private final BoardAuditLogReader logs;
    private final LogPersonalViewService personal;

    public BoardAuditLogController(BoardAuditLogReader logs, LogPersonalViewService personal) {
        this.logs = logs;
        this.personal = personal;
    }

    @GetMapping(value = "/admin/board-audit-logs", produces = MediaType.TEXT_HTML_VALUE)
    public String list(@RequestParam(defaultValue = "1") int page, @RequestParam(required = false) String q,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                       @RequestParam(required = false) String outcome, @RequestParam(required = false) String action,
                       @RequestParam(required = false) Integer hours,
                       @RequestParam(required = false) Long member, @RequestParam(required = false) Long same,
                       Model model) {
        return AuditLogScreen.BOARD.show(model, page, AuditLogFilter.of(q, from, to, outcome, action, hours, member, same), logs);
    }

    /** The row's "더보기" (User-Agent, details), read only when it is opened. */
    @GetMapping(value = "/api/admin/board-audit-logs/{id}/details", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public List<AuditLogDetail> details(@PathVariable Long id) {
        return logs.details(id);
    }

    /** The row's "개인정보 보기": its username and IP whole, audited and limited. */
    @PostMapping(value = "/api/admin/board-audit-logs/{id}/personal", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public LogPersonal personal(@PathVariable Long id) {
        return personal.show("board-audit-logs", id, logs::personal);
    }
}
