package com.javaboard.domain.message;

import com.javaboard.domain.member.User;
import jakarta.persistence.*;
import java.time.Instant;

/** {@code blocker} blocked {@code blocked} ({@code message_blocks}): neither may send the other a message. */
@Entity
@Table(name = "message_blocks")
public class MessageBlock {

    @EmbeddedId
    private MessageBlockId id;

    @MapsId("blockerId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "blocker_id", nullable = false)
    private User blocker;

    @MapsId("blockedId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "blocked_id", nullable = false)
    private User blocked;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Why, if the blocker said (V75, up to 200 characters); administrators see it, the blocked member never. */
    @Column(length = 200)
    private String reason;

    protected MessageBlock() {
    }

    public MessageBlock(User blocker, User blocked) {
        this(blocker, blocked, null);
    }

    public MessageBlock(User blocker, User blocked, String reason) {
        this.id = new MessageBlockId(blocker.getId(), blocked.getId());
        this.blocker = blocker;
        this.blocked = blocked;
        this.reason = reason;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public MessageBlockId getId() { return id; }
    public User getBlocked() { return blocked; }
    public Instant getCreatedAt() { return createdAt; }
    public String getReason() { return reason; }
}
