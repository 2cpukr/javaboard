package com.javaboard.domain.message;

import com.javaboard.domain.member.User;
import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;
import java.time.Instant;

/**
 * A message between two members ({@code messages}): one sender, one receiver. Sending to several members makes one
 * message per receiver. Each side removes it from their own box; once neither keeps it the row is deleted
 * ({@link #keptByNobody()}). The sender is {@code null} once that member is purged, and for a message the site sent
 * ({@link #isFromSite()}: shown with the site's name, nobody to answer, block or report). Each side may also keep it
 * ({@link #keepFor}): the retention period ({@code MessageRetention}) then leaves it in their box. Saved with only the
 * changed columns ({@link DynamicUpdate}): the two sides change their own columns, and one side's change must never
 * write back an older copy of the other's.
 */
@Entity
@DynamicUpdate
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

    @Column(name = "sender_kept", nullable = false)
    private Boolean senderKept = false;

    @Column(name = "receiver_kept", nullable = false)
    private Boolean receiverKept = false;

    /** A site mailing's own page (its formatted body and unsubscribe button, V72), or {@code null} for a member's message. */
    @Column(name = "mailing_url", length = 200)
    private String mailingUrl;

    /** Sent by the site itself (V98): no sender, shown with the site's name. */
    @Column(name = "from_site", nullable = false)
    private Boolean fromSite = false;

    /** What its photos are kept under, shared by the messages of one sending ({@link MessagePhoto}); {@code null}: none. */
    @Column(name = "photo_group_id")
    private Long photoGroupId;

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

    /** A message the site sends to a member (a marketing mailing, a notice), with no sender. */
    public static Message fromSite(User receiver, String title, String content, String mailingUrl) {
        var message = mailing(null, receiver, title, content, mailingUrl);
        message.fromSite = true;
        return message;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    /** The photos of {@code groupId} came with it. */
    public void withPhotos(Long groupId) {
        photoGroupId = groupId;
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
            senderKept = false;
        }
        if (isReceivedBy(userId)) {
            receiverDeleted = true;
            receiverKept = false;
        }
    }

    /** Keeps it in {@code userId}'s box past the retention period, or stops keeping it; only while it is in their box. */
    public void keepFor(Long userId, boolean keep) {
        if (isSentBy(userId) && !senderDeleted) {
            senderKept = keep;
        }
        if (isReceivedBy(userId) && !receiverDeleted) {
            receiverKept = keep;
        }
    }

    /** {@code userId} keeps it (as its sender or receiver). */
    public boolean keptBy(Long userId) {
        return isSentBy(userId) && senderKept || isReceivedBy(userId) && receiverKept;
    }

    /**
     * The retention period ended: each side that did not keep it loses it from their box. Whether the receiver lost a
     * message they had not read yet (their unread count goes down).
     */
    public boolean expire() {
        boolean unreadLost = false;
        if (!receiverKept && !receiverDeleted) {
            unreadLost = readAt == null;
            receiverDeleted = true;
        }
        if (!senderKept) {
            senderDeleted = true;
        }
        return unreadLost;
    }

    /** Neither side keeps it: the sender removed it (or is gone) and so did the receiver. */
    public boolean keptByNobody() {
        return receiverDeleted && (senderDeleted || sender == null);
    }

    public Long getId() { return id; }
    public User getSender() { return sender; }
    public boolean isFromSite() { return Boolean.TRUE.equals(fromSite); }
    public User getReceiver() { return receiver; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public String getMailingUrl() { return mailingUrl; }
    public Long getPhotoGroupId() { return photoGroupId; }
    public Instant getReadAt() { return readAt; }
    public boolean isSenderDeleted() { return senderDeleted; }
    public boolean isReceiverDeleted() { return receiverDeleted; }
    public boolean isSenderKept() { return senderKept; }
    public boolean isReceiverKept() { return receiverKept; }
    public Instant getCreatedAt() { return createdAt; }
}
