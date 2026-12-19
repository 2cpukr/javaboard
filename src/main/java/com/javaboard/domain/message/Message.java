package com.javaboard.domain.message;

import com.javaboard.domain.member.User;
import jakarta.persistence.*;
import java.time.Instant;

/**
 * A message between two members ({@code messages}): one sender, one receiver. Sending to several members makes one
 * message per receiver. Each side removes it from their own box; once neither keeps it the row is deleted
 * ({@link #keptByNobody()}). The sender is {@code null} once that member is purged.
 */
@Entity
@Table(name = "messages")
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id")
    private User sender;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "receiver_id", nullable = false)
    private User receiver;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "sender_deleted", nullable = false)
    private Boolean senderDeleted = false;

    @Column(name = "receiver_deleted", nullable = false)
    private Boolean receiverDeleted = false;

    /** A site mailing's own page (its formatted body and unsubscribe button, V72), or {@code null} for a member's message. */
    @Column(name = "mailing_url", length = 200)
    private String mailingUrl;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Message() {
    }

    public Message(User sender, User receiver, String title, String content) {
        this.sender = sender;
        this.receiver = receiver;
        this.title = title;
        this.content = content;
    }

    /** A message of a site mailing (marketing), with the address of the mailing's own page for its receiver. */
    public static Message mailing(User sender, User receiver, String title, String content, String mailingUrl) {
        var message = new Message(sender, receiver, title, content);
        message.mailingUrl = mailingUrl;
        return message;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public boolean isSentBy(Long userId) {
        return sender != null && sender.getId().equals(userId);
    }

    public boolean isReceivedBy(Long userId) {
        return receiver.getId().equals(userId);
    }

    /** The receiver opened it (the first time counts); whether it was unread. */
    public boolean markRead(Instant at) {
        if (readAt == null) {
            readAt = at;
            return true;
        }
        return false;
    }

    /** Still unread in the receiver's box (counted in their unread messages). */
    public boolean unreadFor(Long userId) {
        return isReceivedBy(userId) && !receiverDeleted && readAt == null;
    }

    /** Takes it out of {@code userId}'s box (sent, received, or both for a message to oneself, which is refused). */
    public void removeFor(Long userId) {
        if (isSentBy(userId)) {
            senderDeleted = true;
        }
        if (isReceivedBy(userId)) {
            receiverDeleted = true;
        }
    }

    /** Neither side keeps it: the sender removed it (or is gone) and so did the receiver. */
    public boolean keptByNobody() {
        return receiverDeleted && (senderDeleted || sender == null);
    }

    public Long getId() { return id; }
    public User getSender() { return sender; }
    public User getReceiver() { return receiver; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public String getMailingUrl() { return mailingUrl; }
    public Instant getReadAt() { return readAt; }
    public boolean isSenderDeleted() { return senderDeleted; }
    public boolean isReceiverDeleted() { return receiverDeleted; }
    public Instant getCreatedAt() { return createdAt; }
}
