package com.javaboard.service.message;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.message.Message;
import com.javaboard.dto.message.MessageForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.repository.message.MessageRepository;
import com.javaboard.service.member.unread.UnreadCounters;
import com.javaboard.service.member.unread.UnreadKind;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.posting.PostingLimits;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Sending and removing messages. A message to several members is one message per receiver, so each pair sees an
 * ordinary one-to-one message ({@link MessageReceivers}: who can be written to). A member may send {@link MessageSettings#dailyLimit()}
 * messages in 24 hours (administrator accounts: no limit). Each side removes a message from their own box; the row goes once neither keeps it.
 */
@Service
public class MessageService {

    private final MessageRepository messages;
    private final UnreadCounters counters;
    private final MemberRecords users;
    private final MessageReceivers receivers;
    private final MessageSettings settings;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;
    private final PostingLimits limits;
    private final MessagePhotos photos;

    public MessageService(MessageRepository messages, MemberRecords users, MessageReceivers receivers,
                          MessageSettings settings, AuditRecorder auditRecorder, ApplicationEventPublisher events,
                          PostingLimits limits, UnreadCounters counters,
                          MessagePhotos photos) {
        this.photos = photos;
        this.counters = counters;
        this.limits = limits;
        this.messages = messages;
        this.users = users;
        this.receivers = receivers;
        this.settings = settings;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    /** Refuses to open the form to a member who may not send even one message now, before they have written it. */
    @Transactional(readOnly = true)
    public void requireOpen(Long senderId) {
        limits.requireMessagesOpen(senderId);
        requireWithinDay(senderId, 1);
    }

    private void requireWithinDay(Long senderId, int more) {
        int limit = limits.messageLimit(senderId, settings.dailyLimit());
        if (limit != PostingLimits.NO_MESSAGE_LIMIT
                && messages.countSentSince(senderId, Instant.now().minus(Duration.ofDays(1))) + more > limit) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, (limit < settings.dailyLimit() ? "새 회원이 " : "")
                    + "24시간 동안 보낼 수 있는 쪽지(" + limit + "통)를 넘습니다. 나중에 다시 보내 주세요.");
        }
    }

    /** Sends the form to each receiver; returns how many messages were sent. Nothing is sent if any receiver is refused. */
    @Transactional
    public int send(Long senderId, MessageForm form) {
        photos.check(form.getFiles());
        limits.requireMessageWaited(senderId);
        var to = receivers.reachable(senderId, form.getRecipients());
        requireWithinDay(senderId, to.size());
        var sender = users.reference(senderId);
        var sent = to.stream()
                .map(receiver -> messages.save(new Message(sender, receiver, form.getTitle(), form.getContent()))).toList();
        // Before the counters are locked: storing a photo takes longer than the rest.
        photos.attach(senderId, sent, form.getFiles());
        for (var message : sent) {
            var receiver = message.getReceiver();
            counters.add(receiver.getId(), UnreadKind.MESSAGE, 1);
            events.publishEvent(new MessageSentEvent(message.getId(), senderId, receiver.getId(), false));
        }
        auditRecorder.recordMemberAction(AuditAction.MESSAGE_SEND, sender, "count=" + to.size());
        return to.size();
    }

    /**
     * Sends one message of a site mailing (marketing) from {@code senderId} to an active member, outside the daily limit;
     * returns {@code false} without sending when either has blocked the other. Not audited per message: the mailing is.
     */
    @Transactional
    public boolean sendMailing(Long senderId, Long receiverId, String title, String content, String mailingUrl) {
        if (receivers.blocked(senderId, receiverId)) {
            return false;
        }
        var message = messages.save(Message.mailing(users.reference(senderId), users.reference(receiverId),
                title, content, mailingUrl));
        counters.add(receiverId, UnreadKind.MESSAGE, 1);
        events.publishEvent(new MessageSentEvent(message.getId(), senderId, receiverId, false));
        return true;
    }

    /**
     * Sends one message from the site itself (no sender, shown with the site's name; a marketing mailing or a notice) to
     * a member, outside any limit and block. Not audited per message: the mailing or the notice is.
     */
    @Transactional
    public void sendFromSite(Long receiverId, String title, String content, String mailingUrl) {
        var message = messages.save(Message.fromSite(users.reference(receiverId), title, content, mailingUrl));
        counters.add(receiverId, UnreadKind.MESSAGE, 1);
        events.publishEvent(new MessageSentEvent(message.getId(), null, receiverId, true));
    }

    /** Whether {@code senderId} may send a message to the member with this nickname (the form's receiver check). */
    @Transactional(readOnly = true)
    public boolean canSendTo(Long senderId, String nickname) {
        try {
            receivers.reachable(senderId, List.of(nickname));
            return true;
        } catch (BusinessException refused) {
            return false;
        }
    }

    /** Removes the member's messages among {@code ids} from their boxes; returns how many were theirs. */
    @Transactional
    public int remove(Long userId, Collection<Long> ids) {
        if (ids.isEmpty()) {
            return 0;
        }
        var owned = messages.lockOwnedBy(userId, ids);
        counters.add(userId, UnreadKind.MESSAGE, -(int) owned.stream().filter(message -> message.unreadFor(userId)).count());
        // Their notifications would lead to a message that is gone.
        events.publishEvent(new MessagesLeftInboxEvent(owned.stream()
                .filter(message -> message.isReceivedBy(userId) && !message.isReceiverDeleted()).map(Message::getId).toList()));
        var gone = new ArrayList<Long>();
        for (var message : owned) {
            message.removeFor(userId);
            if (message.keptByNobody()) {
                messages.delete(message);
                gone.add(message.getPhotoGroupId());
            }
        }
        photos.release(gone);
        return owned.size();
    }
}
