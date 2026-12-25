package com.javaboard.service.notification;

import com.javaboard.domain.common.Summary;
import com.javaboard.domain.notification.Notification;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.notification.NotificationRepository;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.member.unread.UnreadCounters;
import com.javaboard.service.member.unread.UnreadKind;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * Making notifications and a member's actions on their own: open one (marks it read), mark all read, delete one or
 * all. Nobody is notified about what they did themselves. Another member's notification is answered like a missing
 * one (404), so ids reveal nothing.
 */
@Service
public class NotificationService {

    static final String NOT_FOUND = "알림을 찾을 수 없습니다.";

    /** The most notifications one page reads ({@link NotificationQueryService#unreadAbout}). */
    static final int READ_AT_ONCE = 1000;

    private final NotificationRepository notifications;
    private final MemberLookup members;
    private final UnreadCounters counters;
    private final ApplicationEventPublisher events;

    public NotificationService(NotificationRepository notifications, ApplicationEventPublisher events,
                               UnreadCounters counters, MemberLookup members) {
        this.members = members;
        this.counters = counters;
        this.notifications = notifications;
        this.events = events;
    }

    /**
     * Notifies {@code userId} unless there is nobody to tell (withdrawn or purged: they cannot sign in to read it, and
     * a purge must not find it recreated) or they caused it themselves.
     */
    @Transactional
    public void notify(Long userId, NotificationType type, Long actorId, Long targetId, String link, String summary) {
        if (userId == null || userId.equals(actorId) || !members.lockMember(userId)) {
            return;
        }
        var saved = notifications.save(new Notification(userId, type, actorId, targetId, link, summary));
        counters.add(userId, UnreadKind.NOTIFICATION, 1);
        events.publishEvent(new NotificationCreatedEvent(saved.getId(), userId, type));
    }

    /** {@link #notify} unless the same was told already and is still on the member's list (read or not). */
    @Transactional
    public void notifyOnce(Long userId, NotificationType type, Long actorId, Long targetId, String link, String summary) {
        if (userId != null && !notifications.existsByUserIdAndTypeAndTargetIdAndSummary(userId, type, targetId,
                Summary.of(summary, Notification.SUMMARY_LENGTH))) {
            notify(userId, type, actorId, targetId, link, summary);
        }
    }

    /** The notifications quoting this comment show {@code content} from now on, read or not. */
    @Transactional
    public void requote(Long commentId, String content) {
        notifications.changeSummary(NotificationType.quotingComments(), commentId,
                Summary.of(content, Notification.SUMMARY_LENGTH));
    }

    /** Marks the member's notification read and returns where it leads. */
    @Transactional
    public String open(Long memberId, Long id) {
        var notification = mine(memberId, id);
        if (notification.markRead(Instant.now())) {
            counters.add(memberId, UnreadKind.NOTIFICATION, -1);
        }
        return notification.getLink();
    }

    /** Marks read the member's notifications of a type about one target (e.g. a message they opened directly). */
    @Transactional
    public void markRead(Long memberId, NotificationType type, Long targetId) {
        counters.add(memberId, UnreadKind.NOTIFICATION, -notifications.markRead(memberId, type, targetId, Instant.now()));
    }

    /** Marks read the member's own among these (at most {@link #READ_AT_ONCE}), told by a page that showed what they are about. */
    @Transactional
    public void markRead(Long memberId, List<Long> ids) {
        counters.add(memberId, UnreadKind.NOTIFICATION, -notifications.markRead(memberId,
                ids.stream().limit(READ_AT_ONCE).toList(), Instant.now()));
    }

    /** Marks read every member's notifications of a type about these targets: what they told of needs nobody any more. */
    @Transactional
    public void markReadForAll(NotificationType type, Collection<Long> targetIds) {
        var unread = notifications.findByTargets(type, targetIds, Limit.unlimited()).stream()
                .filter(row -> row[2] == null).toList();
        if (!unread.isEmpty()) {
            notifications.markReadByIds(unread.stream().map(row -> (Long) row[0]).toList(), Instant.now());
            counters.removed(UnreadKind.NOTIFICATION, unread.stream().map(row -> (Long) row[1]).toList());
        }
    }

    /** Returns how many were unread. */
    @Transactional
    public int markAllRead(Long memberId) {
        int read = notifications.markAllRead(memberId, Instant.now());
        counters.add(memberId, UnreadKind.NOTIFICATION, -read);
        return read;
    }

    @Transactional
    public void delete(Long memberId, Long id) {
        var notification = mine(memberId, id);
        notifications.delete(notification);
        if (!notification.isRead()) {
            counters.add(memberId, UnreadKind.NOTIFICATION, -1);
        }
    }

    /** Returns how many were deleted. */
    @Transactional
    public int deleteAll(Long memberId) {
        int deleted = notifications.deleteAllOf(memberId);
        counters.clear(memberId, UnreadKind.NOTIFICATION);
        return deleted;
    }

    private Notification mine(Long memberId, Long id) {
        return notifications.findById(id).filter(notification -> notification.belongsTo(memberId))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, NOT_FOUND));
    }
}
