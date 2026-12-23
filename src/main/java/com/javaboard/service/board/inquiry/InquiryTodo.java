package com.javaboard.service.board.inquiry;

import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.admin.dashboard.AdminTodo;
import com.javaboard.service.admin.dashboard.AdminTodoSource;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.board.ManagedBoards;
import com.javaboard.service.board.skin.BoardSkins;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Questions waiting for an answer, a line per open board whose skin collects them ({@code BoardSkin.waitingPath}:
 * 1:1 문의, 상담 문의), for administrators who look after the board ({@link ManagedBoards}).
 */
@Component
@Order(20)
class InquiryTodo implements AdminTodoSource {

    private final BoardDirectory boards;
    private final BoardSkins skins;
    private final ManagedBoards managed;
    private final CurrentAdmin currentAdmin;
    private final ArticleSummaryRepository summaries;

    InquiryTodo(BoardDirectory boards, BoardSkins skins, ManagedBoards managed, CurrentAdmin currentAdmin,
                ArticleSummaryRepository summaries) {
        this.boards = boards;
        this.skins = skins;
        this.managed = managed;
        this.currentAdmin = currentAdmin;
        this.summaries = summaries;
    }

    @Override
    public List<AdminTodo> waiting() {
        var asking = boards.all().stream().filter(BoardEntry::open).filter(board -> waitingPath(board) != null).toList();
        if (asking.isEmpty()) {
            return List.of();
        }
        var mine = managed.of(currentAdmin.require().getUser().getId());
        return asking.stream().filter(board -> mine == null || mine.contains(board.id()))
                .map(board -> new AdminTodo(board.name(), summaries.countUnanswered(board.id()), waitingPath(board)))
                .toList();
    }

    private String waitingPath(BoardEntry board) {
        return skins.of(board.skin()).waitingPath("/boards/" + board.code());
    }
}
