package com.javaboard.domain.audit;

import com.javaboard.domain.member.User;
import jakarta.persistence.*;

/**
 * What a member wrote or moderated on a board ({@code board_audit_logs}): the board and the post or comment. The
 * board id is kept without a foreign key, so the log outlives the board.
 */
@Entity
@Table(name = "board_audit_logs")
public class BoardAuditLog extends AuditLogEntry {

    @Column(name = "board_id")
    private Long boardId;

    @Column(name = "target_type", length = 50)
    private String targetType;

    @Column(name = "target_id", length = 100)
    private String targetId;

    /** The AI app ({@code mcp_clients}) whose request did it (V159), or null. */
    @Column(name = "mcp_client_id", updatable = false)
    private Long mcpClientId;

    protected BoardAuditLog() {
    }

    public BoardAuditLog(User member, AuditActionType action, Long boardId, Long targetId, AuditOrigin origin, String detail) {
        super(member, action, origin, detail);
        this.boardId = boardId;
        this.targetType = action.targetType();
        this.targetId = String.valueOf(targetId);
    }

    /** Keeps the AI app whose request did it ({@code null}: none). */
    public BoardAuditLog doneWith(Long mcpClientId) {
        this.mcpClientId = mcpClientId;
        return this;
    }

    public Long getMcpClientId() { return mcpClientId; }
    public Long getBoardId() { return boardId; }
    public String getTargetType() { return targetType; }
    public String getTargetId() { return targetId; }
}
