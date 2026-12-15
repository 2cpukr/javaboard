package com.javaboard.domain.mcp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Calls to the MCP connector in a month (V63 {@code mcp_usage}): by a member ({@code userId}) or a visitor's address
 * ({@code ipAddress}), on a board ({@code boardId}, {@value #NO_BOARD} for calls on no board). Raised in batches by
 * {@code McpUsageCounter}; readers add up rows with the same keys.
 */
@Entity
@Table(name = "mcp_usage")
public class McpUsage {

    /** {@code boardId} of calls on no board (the board list, a member's notifications). */
    public static final long NO_BOARD = 0;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The first day of the month (storage time zone). */
    @Column(name = "usage_month", nullable = false)
    private LocalDate usageMonth;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "board_id", nullable = false)
    private Long boardId;

    @Column(name = "calls", nullable = false)
    private long calls;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected McpUsage() {
    }

    public McpUsage(LocalDate usageMonth, Long userId, String ipAddress, Long boardId, long calls) {
        this.usageMonth = usageMonth;
        this.userId = userId;
        this.ipAddress = ipAddress;
        this.boardId = boardId;
        this.calls = calls;
    }

    @PrePersist
    protected void onCreate() {
        var now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public LocalDate getUsageMonth() { return usageMonth; }
    public Long getUserId() { return userId; }
    public String getIpAddress() { return ipAddress; }
    public Long getBoardId() { return boardId; }
    public long getCalls() { return calls; }
}
