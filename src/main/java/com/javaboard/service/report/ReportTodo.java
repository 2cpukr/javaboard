package com.javaboard.service.report;

import com.javaboard.domain.report.ReportStatus;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.admin.dashboard.AdminTodo;
import com.javaboard.service.admin.dashboard.AdminTodoSource;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/** Reports nobody has handled yet, for administrators who may open 신고 관리. */
@Component
@Order(10)
class ReportTodo implements AdminTodoSource {

    private final AdminMenuAccess menuAccess;
    private final BoardReportQueryService reports;

    ReportTodo(AdminMenuAccess menuAccess, BoardReportQueryService reports) {
        this.menuAccess = menuAccess;
        this.reports = reports;
    }

    @Override
    public List<AdminTodo> waiting() {
        if (!menuAccess.canRead(BoardReportQueryService.MENU)) {
            return List.of();
        }
        return List.of(new AdminTodo("신고", reports.statusCounts(null).get(ReportStatus.OPEN), "/admin/reports"));
    }
}
