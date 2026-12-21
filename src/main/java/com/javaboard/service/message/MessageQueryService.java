package com.javaboard.service.message;

import com.javaboard.domain.member.User;
import com.javaboard.domain.message.Message;
import com.javaboard.domain.message.MessageSummary;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.message.MessageBox;
import com.javaboard.dto.message.MessagePage;
import com.javaboard.dto.message.MessageRow;
import com.javaboard.dto.message.MessageSearch;
import com.javaboard.dto.message.MessageView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.common.TextMatch;
import com.javaboard.repository.message.MessageRepository;
import com.javaboard.repository.message.MessageSummaryRepository;
import com.javaboard.repository.common.MatchingIds;
import com.javaboard.service.member.unread.UnreadCounters;
import com.javaboard.service.member.unread.UnreadKind;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.GeneralSiteSettings;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Reading a member's messages: the boxes a page at a time ({@link MessageSettings#pageSize()}), the unread count, and one message, which only its sender
 * and receiver may open (403 for anyone else). The receiver opening it marks it read.
 */
@Service
public class MessageQueryService {

    private static final String NOT_FOUND = "쪽지를 찾을 수 없습니다.";

    private final MessageRepository messages;
    private final MessageSummaryRepository summaries;
    private final UnreadCounters counters;
    private final MemberDisplayNames displayNames;
    private final MessageBlockService blocks;
    private final DisplayTime displayTime;
    private final ApplicationEventPublisher events;
    private final MessageSettings settings;
    private final GeneralSiteSettings site;

    public MessageQueryService(MessageRepository messages, MessageSummaryRepository summaries, MemberDisplayNames displayNames, MessageBlockService blocks,
                               DisplayTime displayTime, ApplicationEventPublisher events, MessageSettings settings,
                               UnreadCounters counters, GeneralSiteSettings site) {
        this.site = site;
        this.counters = counters;
        this.settings = settings;
        this.messages = messages;
        this.summaries = summaries;
        this.displayNames = displayNames;
        this.blocks = blocks;
        this.displayTime = displayTime;
        this.events = events;
    }

    /**
     * Page {@code page} (1-based; past the end shows the last page) of a box, only the messages matching
     * {@code search} when it is active. The rows read {@link MessageSummary}, never the messages' text.
     */
    @Transactional(readOnly = true)
    public MessagePage page(Long userId, MessageBox box, int page, MessageSearch search) {
        int requested = PageNavigation.index(page);
        Specification<MessageSummary> where = inBox(userId, box);
        if (search.active()) {
            where = where.and(search.field() == MessageSearch.Field.NICKNAME
                    ? withMember(userId, box, displayNames.idOf(search.query()).orElse(null))
                    : MatchingIds.of(Message.class, matching(search)));
        }
        var result = load(where, requested);
        if (requested > 0 && requested >= result.getTotalPages() && result.getTotalPages() > 0) {
            result = load(where, result.getTotalPages() - 1);
        }
        var counterparts = result.getContent().stream()
                .map(message -> counterpart(message, received(message, box, userId))).map(this::idOf).toList();
        var names = displayNames.of(counterparts);
        var rows = result.getContent().stream().map(message -> {
            boolean received = received(message, box, userId);
            boolean fromSite = received && message.isFromSite();
            return new MessageRow(message.getId(), fromSite ? site.title()
                    : MemberDisplayNames.nameOf(names, idOf(counterpart(message, received))),
                    message.getTitle(), displayTime.formatShort(message.getCreatedAt()),
                    displayTime.format(message.getReadAt()), received,
                    received ? message.isReceiverKept() : message.isSenderKept(), fromSite);
        }).toList();
        return new MessagePage(box, rows, result.getTotalElements(),
                PageNavigation.of(result.getNumber() + 1, Math.max(result.getTotalPages(), 1)), search);
    }

    /** The member's unread count as kept on their account (not counted). */
    public long unreadCount(Long userId) {
        return counters.current(userId).messages();
    }

    /** Counts the member's unread messages again (opening a box) and returns the count. */
    public long recountUnread(Long userId) {
        return counters.sync(userId).messages();
    }

    /**
     * Opens a message for {@code userId}: from the inbox when they received it, otherwise from the sent box. Marks it
     * read when the receiver opens it.
     */
    @Transactional
    public MessageView open(Long userId, Long messageId) {
        var message = messages.lockById(messageId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, NOT_FOUND));
        boolean received = message.isReceivedBy(userId) && !message.isReceiverDeleted();
        boolean sent = message.isSentBy(userId) && !message.isSenderDeleted();
        if (!message.isReceivedBy(userId) && !message.isSentBy(userId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "이 쪽지를 볼 수 없습니다.");
        }
        if (!received && !sent) {
            throw new BusinessException(HttpStatus.NOT_FOUND, NOT_FOUND);
        }
        var box = received ? MessageBox.INBOX : MessageBox.SENT;
        if (received) {
            if (message.markRead(Instant.now())) {
                counters.add(userId, UnreadKind.MESSAGE, -1);
            }
            events.publishEvent(new MessageOpenedEvent(message.getId(), userId, message.isFromSite()));
        }
        var other = counterpart(message, box);
        Long otherId = idOf(other);
        boolean fromSite = received && message.isFromSite();
        String name = fromSite ? site.title() : MemberDisplayNames.nameOf(displayNames.of(otherId == null ? List.of()
                : List.of(otherId)), otherId);
        String nickname = fromSite || MemberDisplayNames.GONE.equals(name) ? null : name;
        boolean blockable = received && !fromSite && nickname != null
                && blocks.blockable(userId, otherId);
        return new MessageView(message.getId(), box, name, nickname, message.getTitle(), message.getContent(),
                displayTime.format(message.getCreatedAt()), displayTime.format(message.getReadAt()),
                otherId != null && blocks.hasBlocked(userId, otherId), userId.equals(otherId),
                box == MessageBox.INBOX ? message.getMailingUrl() : null,
                received ? message.isReceiverKept() : message.isSenderKept(), fromSite, blockable);
    }

    /** A message {@code userId} received and keeps (for reporting it); 404 otherwise, without marking it read. */
    @Transactional(readOnly = true)
    public com.javaboard.dto.message.ReceivedMessage received(Long userId, Long messageId) {
        var message = messages.findById(messageId)
                .filter(found -> found.isReceivedBy(userId) && !found.isReceiverDeleted())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, NOT_FOUND));
        var sender = message.getSender();
        return new com.javaboard.dto.message.ReceivedMessage(message.getId(), sender == null ? null : sender.getId(),
                message.getTitle(), message.getContent());
    }

    /**
     * The title of an answer to message {@code messageId}: "Re: " in front (once), cut to the title limit. Opens the
     * message like {@link #open}, so only its sender or receiver gets it.
     */
    @Transactional
    public String replyTitle(Long userId, Long messageId) {
        var title = open(userId, messageId).title();
        var answer = title.startsWith("Re: ") ? title : "Re: " + title;
        return answer.length() > 200 ? answer.substring(0, 200) : answer;
    }

    private Page<MessageSummary> load(Specification<MessageSummary> where, int page) {
        return summaries.findAll(where, PageRequest.of(page, settings.pageSize(), Sort.by(Sort.Direction.DESC, "id")));
    }

    /**
     * The box's messages the member has not removed: received for the inbox, sent for the sent box, and for the kept
     * box the ones they keep on either side.
     */
    private static <T> Specification<T> inBox(Long userId, MessageBox box) {
        return (root, query, cb) -> switch (box) {
            case INBOX -> cb.and(cb.equal(root.get("receiver").get("id"), userId), cb.isFalse(root.get("receiverDeleted")));
            case SENT -> cb.and(cb.equal(root.get("sender").get("id"), userId), cb.isFalse(root.get("senderDeleted")));
            case KEPT -> cb.or(
                    cb.and(cb.equal(root.get("receiver").get("id"), userId), cb.isFalse(root.get("receiverDeleted")),
                            cb.isTrue(root.get("receiverKept"))),
                    cb.and(cb.equal(root.get("sender").get("id"), userId), cb.isFalse(root.get("senderDeleted")),
                            cb.isTrue(root.get("senderKept"))));
        };
    }

    /** Whether the row is one the member received: always in the inbox, never in the sent box, as kept in the kept box. */
    private static boolean received(MessageSummary message, MessageBox box, Long userId) {
        return switch (box) {
            case INBOX -> true;
            case SENT -> false;
            case KEPT -> message.getReceiver().getId().equals(userId) && message.isReceiverKept();
        };
    }

    /**
     * The box's messages exchanged with one member (the other side of each row; nobody by that nickname, nothing).
     * Read on the summary rows, so the text is never looked at.
     */
    private static Specification<MessageSummary> withMember(Long userId, MessageBox box, Long otherId) {
        return (root, query, cb) -> {
            if (otherId == null) {
                return cb.disjunction();
            }
            var from = cb.equal(root.get("sender").get("id"), otherId);
            var to = cb.equal(root.get("receiver").get("id"), otherId);
            return switch (box) {
                case INBOX -> from;
                case SENT -> to;
                case KEPT -> cb.or(cb.and(from, cb.equal(root.get("receiver").get("id"), userId)),
                        cb.and(to, cb.equal(root.get("sender").get("id"), userId)));
            };
        };
    }

    private static Specification<Message> matching(MessageSearch search) {
        return switch (search.field()) {
            case NICKNAME -> throw new IllegalArgumentException("Nickname searches look up the member");
            case TITLE -> TextMatch.contains("title", search);
            case CONTENT -> TextMatch.contains("content", search);
            case TITLE_CONTENT -> TextMatch.eitherContains("title", "content", search);
        };
    }

    private static User counterpart(Message message, MessageBox box) {
        return box == MessageBox.INBOX ? message.getSender() : message.getReceiver();
    }

    private static User counterpart(MessageSummary message, boolean received) {
        return received ? message.getSender() : message.getReceiver();
    }

    private Long idOf(User user) {
        return user == null ? null : user.getId();
    }
}
