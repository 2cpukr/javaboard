package com.javaboard.service.auditlog;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.audit.BoardAuditLog;
import com.javaboard.service.address.AddressRows;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** The posts and comments written from an address. */
@Component
@Order(50)
public class BoardTrail extends AuditTrail<BoardAuditLog> {

    private static final Map<String, Set<AuditAction>> WORDS = inOrder(List.of(
            Map.entry("글", Set.of(AuditAction.ARTICLE_CREATE, AuditAction.ARTICLE_REPLY)),
            Map.entry("댓글", Set.of(AuditAction.COMMENT_CREATE))));

    public BoardTrail(BoardAuditLogReader reader, AddressRows rows) {
        super(BoardAuditLog.class, "board-audit-logs", reader, rows);
    }

    @Override
    protected String place() {
        return "글·댓글";
    }

    @Override
    protected Map<String, Set<AuditAction>> words() {
        return WORDS;
    }

    @Override
    protected String others() {
        return "수정·삭제 등";
    }

    @Override
    protected Optional<String> none() {
        return Optional.of("쓴 것 없음");
    }
}
