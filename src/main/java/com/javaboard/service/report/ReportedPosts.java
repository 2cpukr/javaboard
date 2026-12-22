package com.javaboard.service.report;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.repository.report.BoardReportRepository;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.board.PostHandler;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * An administrator who may change things on the reports menu handles the posts that were reported (themselves or a
 * comment under them), and no others: reads them and makes them secret (비밀글로), but does not delete them (사용자 결정 2026-12-22). A report they made with their own member account does not count.
 */
@Component
class ReportedPosts implements PostHandler {

    private final AdminMenuAccess menus;
    private final BoardReportRepository reports;

    ReportedPosts(AdminMenuAccess menus, BoardReportRepository reports) {
        this.menus = menus;
        this.reports = reports;
    }

    @Override
    public boolean handles(Authentication authentication, Long boardId, Long articleId) {
        return menus.can(authentication, BoardReportQueryService.MENU, AclPermission.MANAGE)
                && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && reports.reportedByOthers(boardId, articleId, principal.getUserId());
    }
}
