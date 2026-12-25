package com.javaboard.domain.message;

import com.javaboard.domain.member.User;
import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

/**
 * A message as the boxes list it: the columns of {@code messages} a row shows, without its text ({@code content}), so
 * a page of the inbox or the sent box never reads the messages' text. Read-only; messages are written through
 * {@link Message}.
 */
@Entity
@Immutable
@Table(name = "messages")
public class MessageSummary {

    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id", insertable = false, updatable = false)
    private User sender;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "receiver_id", nullable = false, insertable = false, updatable = false)
    private User receiver;

    @Column(nullable = false, length = 200, insertable = false, updatable = false)
    private String title;

    @Column(name = "read_at", insertable = false, updatable = false)
    private Instant readAt;

    @Column(name = "sender_deleted", nullable = false, insertable = false, updatable = false)
    private Boolean senderDeleted;

    @Column(name = "receiver_deleted", nullable = false, insertable = false, updatable = false)
    private Boolean receiverDeleted;

    @Column(name = "sender_kept", nullable = false, insertable = false, updatable = false)
    private Boolean senderKept;

    @Column(name = "receiver_kept", nullable = false, insertable = false, updatable = false)
    private Boolean receiverKept;

    @Column(name = "from_site", nullable = false, insertable = false, updatable = false)
    private Boolean fromSite;

    @Column(name = "photo_group_id", insertable = false, updatable = false)
    private Long photoGroupId;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected MessageSummary() {
    }

    public Long getId() { return id; }
    public User getSender() { return sender; }
    public boolean isFromSite() { return Boolean.TRUE.equals(fromSite); }
    public User getReceiver() { return receiver; }
    public String getTitle() { return title; }
    public Instant getReadAt() { return readAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Long getPhotoGroupId() { return photoGroupId; }
    public boolean hasPhotos() { return photoGroupId != null; }

    /** {@code userId} sent or received it and has not removed it. */
    public boolean inBoxOf(Long userId) {
        return receiver.getId().equals(userId) && !receiverDeleted
                || sender != null && sender.getId().equals(userId) && !senderDeleted;
    }

    public boolean isSenderKept() { return senderKept; }
    public boolean isReceiverKept() { return receiverKept; }
}
