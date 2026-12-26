package com.javaboard.controller.admin.audit;

import com.javaboard.controller.admin.AdminListPage;
import com.javaboard.domain.audit.AuditLogKind;
import com.javaboard.dto.audit.AuditLogFilter;
import com.javaboard.service.auditlog.AuditLogReader;
import org.springframework.ui.Model;


/**
 * One audit log screen ({@code admin/audit-logs.html}, shared by all four): its menu key (page {@code /admin/<menu>}),
 * heading, description, whether rows have an outcome column, and which table's actions it lists. All but the
 * administrators' own show usernames and addresses masked.
 */
record AuditLogScreen(String menu, String title, String description, boolean outcomes, AuditLogKind kind) {

    static final AuditLogScreen ADMIN = new AuditLogScreen("audit-logs", "관리자 감사 로그",
            "관리자가 바꾼 설정·회원·게시판·관리자 계정 기록", false, AuditLogKind.ADMIN);
    static final AuditLogScreen MEMBER = new AuditLogScreen("member-audit-logs", "회원 감사 로그",
            "회원 본인의 가입·정보 수정·탈퇴·SNS 연동 기록", false, AuditLogKind.MEMBER);
    static final AuditLogScreen BOARD = new AuditLogScreen("board-audit-logs", "게시판 감사 로그",
            "회원의 글·댓글 작성·수정·삭제와 게시판 관리자의 공지·삭제 기록", false, AuditLogKind.BOARD);
    static final AuditLogScreen SECURITY = new AuditLogScreen("security-logs", "보안 로그",
            "로그인 성공·실패와 접근 거부 기록", true, AuditLogKind.SECURITY);

    /** Whether the rows' usernames and addresses are masked, each with a "개인정보 보기". */
    public boolean masked() {
        return kind != AuditLogKind.ADMIN;
    }

    /**
     * Puts one page (1-based) of the reader's logs that the filter keeps, the filter and this screen into the model;
     * returns the view. The outcome is only a filter where rows have one.
     */
    String show(Model model, int page, AuditLogFilter requested, AuditLogReader<?> reader) {
        var filter = outcomes ? requested : requested.withoutOutcome();
        AdminListPage.show(model, "logs", page, number -> reader.findPage(filter, number));
        model.addAttribute("screen", this);
        model.addAttribute("filter", filter);
        model.addAttribute("memberName", reader.memberName(filter));
        model.addAttribute("sameIp", reader.addressName(filter));
        model.addAttribute("listUrl", filter.link("/admin/" + menu));
        return "admin/audit-logs";
    }
}
