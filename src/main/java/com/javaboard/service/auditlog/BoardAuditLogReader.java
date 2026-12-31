package com.javaboard.service.auditlog;

import com.javaboard.domain.audit.BoardAuditLog;
import com.javaboard.dto.audit.AuditLogView;
import com.javaboard.repository.audit.BoardAuditLogRepository;
import com.javaboard.service.board.BoardDirectory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Members' writing on boards ({@code board_audit_logs}), shown with the board and the post or comment, e.g.
 * {@code 커뮤니티 › 자유게시판 · 글 #12} (board names read once per page; a deleted board shows its number).
 */
@Service
public class BoardAuditLogReader extends AuditLogReader<BoardAuditLog> {

    private final BoardDirectory boards;

    public BoardAuditLogReader(BoardAuditLogRepository repository, AuditLogPaging paging, BoardDirectory boards) {
        super(repository, paging);
        this.boards = boards;
    }

    @Override
    protected List<AuditLogView> views(List<BoardAuditLog> logs) {
        var names = logs.stream().anyMatch(log -> log.getBoardId() != null) ? boards.labels() : Map.<Long, String>of();
        return logs.stream().map(log -> view(log, target(log, names))).toList();
    }

    @Override
    protected AuditLogView toView(BoardAuditLog log) {
        return view(log, target(log, Map.of()));
    }

    private String target(BoardAuditLog log, Map<Long, String> boardNames) {
        var post = target(log.getTargetType(), String.valueOf(log.getTargetId()));
        if (log.getBoardId() == null) {
            return post;
        }
        return boardNames.getOrDefault(log.getBoardId(), "게시판 #" + log.getBoardId()) + " · " + post;
    }
}
