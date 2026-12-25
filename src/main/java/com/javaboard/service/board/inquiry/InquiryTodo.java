package com.javaboard.service.board.inquiry;

import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.admin.dashboard.AdminTodo;
import com.javaboard.service.admin.dashboard.AdminTodoSource;
import com.javaboard.service.board.BoardTodoSource;
import com.javaboard.service.board.ManagedBoards;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Questions waiting for an answer: a line per open board that takes them ({@link InquiryBoards}) on the dashboard of
 * administrators who look after the board ({@link ManagedBoards}), and the number in the menu of its managers.
 */
@Component
@Order(20)
class InquiryTodo implements AdminTodoSource, BoardTodoSource {

    private final InquiryBoards boards;
    private final ManagedBoards managed;
    private final CurrentAdmin currentAdmin;
    private final ArticleSummaryRepository summaries;

    InquiryTodo(InquiryBoards boards, ManagedBoards managed, CurrentAdmin currentAdmin,
                ArticleSummaryRepository summaries) {
        this.boards = boards;
        this.managed = managed;
        this.currentAdmin = currentAdmin;
        this.summaries = summaries;
    }

    @Override
    public List<AdminTodo> waiting() {
        var asking = boards.open();
        if (asking.isEmpty()) {
            return List.of();
        }
        var mine = managed.of(currentAdmin.require().getUser().getId());
        return asking.stream().filter(board -> mine == null || mine.contains(board.id()))
                .map(board -> new AdminTodo(board.name(), summaries.countUnanswered(board.id()), boards.waitingPath(board)))
                .toList();
    }

    @Override
    public Map<Long, Long> waitingByBoard() {
        return boards.open().stream().collect(Collectors.toMap(BoardEntry::id, board -> summaries.countUnanswered(board.id())));
    }
}
