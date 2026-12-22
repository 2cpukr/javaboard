package com.javaboard.service.message;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.User;
import com.javaboard.domain.message.Message;
import com.javaboard.dto.message.MessageForm;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.repository.message.MessageRepository;
import com.javaboard.service.member.unread.UnreadCounters;
import com.javaboard.service.member.unread.UnreadKind;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.posting.PostingLimits;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Sending and removing messages. A message to several members is one message per receiver, so each pair sees an
 * ordinary one-to-one message. Receivers are ACTIVE accounts (members, and administrators other than the top
 * administrator with a profile nickname) picked by exact nickname, the sender included (a message to oneself, used as a memo, goes through the same checks and counts toward the same limit), and
 * nobody on either side of a block ({@link MessageBlockService}); all of them are refused with the same
 * words, so a member cannot tell whether someone blocked them. A member may send {@link MessageSettings#dailyLimit()}
 * messages in 24 hours (administrator accounts: no limit). Each side removes a message from their own box; the row goes once neither keeps it.
 */
@Service
public class MessageService {

    static final String UNREACHABLE = "쪽지를 받을 수 없는 회원입니다";

    private final MessageRepository messages;
    private final UnreadCounters counters;
    private final MemberRecords users;
    private final MemberLookup memberLookup;
    private final MessageBlockService blocks;
    private final MessageSettings settings;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;
    private final PostingLimits limits;

    public MessageService(MessageRepository messages, MemberRecords users, MemberLookup memberLookup,
                          MessageBlockService blocks, MessageSettings settings, AuditRecorder auditRecorder,
                          ApplicationEventPublisher events, PostingLimits limits, UnreadCounters counters) {
        this.counters = counters;
        this.limits = limits;
        this.messages = messages;
        this.users = users;
        this.memberLookup = memberLookup;
        this.blocks = blocks;
        this.settings = settings;
        this.auditRecorder = auditRecorder;
        this.events = events;
    }

    /** Sends the form to each receiver; returns how many messages were sent. Nothing is sent if any receiver is refused. */
    @Transactional
    public int send(Long senderId, MessageForm form) {
        limits.requireMessageWaited(senderId);
        var receivers = reachable(senderId, form.getRecipients());
        var since = Instant.now().minus(Duration.ofDays(1));
        int limit = limits.messageLimit(senderId, settings.dailyLimit());
        if (limit != PostingLimits.NO_MESSAGE_LIMIT && messages.countSentSince(senderId, since) + receivers.size() > limit) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, (limit < settings.dailyLimit() ? "새 회원이 " : "")
                    + "24시간 동안 보낼 수 있는 쪽지(" + limit + "통)를 넘습니다. 나중에 다시 보내 주세요.");
        }
        var sender = users.reference(senderId);
        for (var receiver : receivers) {
            var message = messages.save(new Message(sender, receiver, form.getTitle(), form.getContent()));
            counters.add(receiver.getId(), UnreadKind.MESSAGE, 1);
            events.publishEvent(new MessageSentEvent(message.getId(), senderId, receiver.getId(), false));
        }
        auditRecorder.recordMemberAction(AuditAction.MESSAGE_SEND, sender, "count=" + receivers.size());
        return receivers.size();
    }

    /**
     * Sends one message of a site mailing (marketing) from {@code senderId} to an active member, outside the daily limit;
     * returns {@code false} without sending when either has blocked the other. Not audited per message: the mailing is.
     */
    @Transactional
    public boolean sendMailing(Long senderId, Long receiverId, String title, String content, String mailingUrl) {
        if (!blocks.blockedEitherWay(senderId, List.of(receiverId)).isEmpty()) {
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
            reachable(senderId, List.of(nickname));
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
        for (var message : owned) {
            message.removeFor(userId);
            if (message.keptByNobody()) {
                messages.delete(message);
            }
        }
        return owned.size();
    }

    /** The receivers by nickname, in the order given; refuses the whole list when any of them cannot receive. */
    private List<User> reachable(Long senderId, List<String> nicknames) {
        if (nicknames.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "recipients", "받는 사람을 입력하세요.");
        }
        Map<String, User> found = memberLookup.activeByNickname(nicknames);
        var blocked = blocks.blockedEitherWay(senderId, found.values().stream().map(User::getId).toList());
        var refused = nicknames.stream().filter(name -> {
            var user = found.get(name);
            return user == null || blocked.contains(user.getId());
        }).toList();
        if (!refused.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "recipients",
                    UNREACHABLE + ": " + String.join(", ", refused));
        }
        return nicknames.stream().map(found::get).toList();
    }
}
