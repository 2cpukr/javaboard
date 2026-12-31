package com.javaboard.service.report;

import com.javaboard.repository.board.BoardEntry;
import com.javaboard.security.menu.AdminMenuAccess;
import com.javaboard.service.admin.dashboard.AdminTodo;
import com.javaboard.service.admin.dashboard.AdminTodoSource;
import com.javaboard.service.board.BoardTodoSource;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Posts, comments and messages with a report nobody has handled yet: a line on the dashboard of administrators who may
 * open 신고 관리, and the line in the menu of each board's managers.
 */
@Component
@Order(10)
class ReportTodo implements AdminTodoSource, BoardTodoSource {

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
        return List.of(new AdminTodo("신고", reports.openCounts().values().stream().mapToLong(Long::longValue).sum(),
                "/admin/reports"));
    }

    @Override
    public String kind() {
        return "신고";
    }

    @Override
    public String handledAt(BoardEntry board) {
        return "/boards/" + board.code() + "/reports";
    }

    @Override
    public Map<Long, Long> waitingByBoard() {
        return reports.openCounts();
    }
}
