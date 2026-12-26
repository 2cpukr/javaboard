package com.javaboard.service.point;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.point.BoardPointSettings;
import com.javaboard.dto.point.BoardPointRules;
import com.javaboard.repository.point.BoardPointSettingsRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.BoardAdminService;
import com.javaboard.service.board.BoardCopyEvent;
import com.javaboard.service.board.BoardDeletingEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

/** Each board's points ({@code board_point_settings}); a board without a row uses none. Removed with the board. */
@Service
public class BoardPointSettingsService {

    private final BoardPointSettingsRepository repository;
    private final BoardAdminService boards;
    private final AuditRecorder auditRecorder;

    public BoardPointSettingsService(BoardPointSettingsRepository repository, BoardAdminService boards,
                                     AuditRecorder auditRecorder) {
        this.repository = repository;
        this.boards = boards;
        this.auditRecorder = auditRecorder;
    }

    @Transactional(readOnly = true)
    public BoardPointRules rules(Long boardId) {
        return repository.findById(boardId).map(BoardPointSettingsService::toRules).orElse(BoardPointRules.NONE);
    }

    /** Every board's rules that have a row, by board id (one query; boards without a row are off). */
    @Transactional(readOnly = true)
    public Map<Long, BoardPointRules> allRules() {
        var all = new HashMap<Long, BoardPointRules>();
        repository.findAll().forEach(row -> all.put(row.getBoardId(), toRules(row)));
        return all;
    }

    /** The board's rules for an administrator (404 for no board). */
    @Transactional(readOnly = true)
    public BoardPointRules find(Long boardId) {
        boards.requireExists(boardId);
        return rules(boardId);
    }

    @Transactional
    public BoardPointRules save(Long boardId, BoardPointRules rules) {
        boards.requireExists(boardId);
        var settings = repository.findById(boardId).orElseGet(() -> new BoardPointSettings(boardId));
        settings.change(rules.enabled(), rules.write(), rules.read(), rules.comment(), rules.articleDelete(),
                rules.commentDelete(), rules.recommended());
        repository.save(settings);
        auditRecorder.recordAdminAction(AuditAction.BOARD_POINT_UPDATE, String.valueOf(boardId),
                "enabled=" + rules.enabled() + ", write=" + rules.write() + ", read=" + rules.read() + ", comment="
                        + rules.comment() + ", articleDelete=" + rules.articleDelete() + ", commentDelete="
                        + rules.commentDelete() + ", recommended=" + rules.recommended());
        return toRules(settings);
    }

    @EventListener
    public void onBoardCopy(BoardCopyEvent event) {
        if (event.copy().points()) {
            save(event.boardId(), rules(event.copy().from()));
        }
    }

    @EventListener
    public void onBoardDeleting(BoardDeletingEvent event) {
        repository.findById(event.boardId()).ifPresent(repository::delete);
    }

    private static BoardPointRules toRules(BoardPointSettings settings) {
        return new BoardPointRules(settings.isEnabled(), settings.getWritePoints(), settings.getReadPoints(),
                settings.getCommentPoints(), settings.getArticleDeletePoints(), settings.getCommentDeletePoints(),
                settings.getRecommendedPoints());
    }
}
