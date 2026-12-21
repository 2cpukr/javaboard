package com.javaboard.service.notification;

import com.javaboard.service.settings.GeneralSiteSettings;

import com.javaboard.domain.notification.Notification;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.notification.NotificationFilter;
import com.javaboard.dto.notification.NotificationListView;
import com.javaboard.dto.notification.NotificationPush;
import com.javaboard.dto.notification.NotificationView;
import com.javaboard.repository.notification.NotificationRepository;
import com.javaboard.service.member.unread.UnreadCounters;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * A member's notifications page (one names query, and one post-title query per kind that names a post
 * ({@link NotificationPosts}), per page) and unread count.
 */
@Service
public class NotificationQueryService {

    public static final int PAGE_SIZE = 20;
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final NotificationRepository notifications;
    private final UnreadCounters counters;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;
    private final GeneralSiteSettings site;
    private final Map<NotificationType, NotificationPosts> posts = new EnumMap<>(NotificationType.class);

    public NotificationQueryService(NotificationRepository notifications, MemberDisplayNames names, DisplayTime displayTime,
                                    List<NotificationPosts> posts, UnreadCounters counters, GeneralSiteSettings site) {
        this.site = site;
        this.counters = counters;
        this.notifications = notifications;
        this.names = names;
        this.displayTime = displayTime;
        posts.forEach(bean -> bean.types().forEach(type -> this.posts.put(type, bean)));
    }

    /** Page {@code page} (1-based; past the end shows the last page) of all of them or only the unread ones. */
    @Transactional(readOnly = true)
    public NotificationListView page(Long memberId, int page, NotificationFilter filter) {
        var result = find(memberId, filter, PageRequest.of(PageNavigation.index(page), PAGE_SIZE, NEWEST_FIRST));
        if (result.getTotalPages() > 0 && result.getNumber() >= result.getTotalPages()) {
            result = find(memberId, filter, PageRequest.of(result.getTotalPages() - 1, PAGE_SIZE, NEWEST_FIRST));
        }
        var actors = names.of(result.getContent().stream().map(Notification::getActorId).toList());
        var titles = postTitles(result.getContent());
        var items = result.getContent().stream().map(notification -> view(notification, actors, titles)).toList();
        var total = filter.unreadOnly() ? notifications.countByUserId(memberId) : result.getTotalElements();
        return new NotificationListView(items, PageNavigation.of(result.getNumber() + 1, result.getTotalPages()),
                total, unreadCount(memberId), filter.param());
    }

    private Page<Notification> find(Long memberId, NotificationFilter filter, Pageable pageable) {
        return filter.unreadOnly() ? notifications.findByUserIdAndReadAtIsNull(memberId, pageable)
                : notifications.findByUserId(memberId, pageable);
    }

    /**
     * One notification as a push message (title: its kind; text: who did what, and about which post or text) with
     * where it leads; empty when it is gone.
     */
    @Transactional(readOnly = true)
    public Optional<NotificationPush> push(Long notificationId) {
        return notifications.findById(notificationId).map(notification -> {
            var view = view(notification, names.of(java.util.Arrays.asList(notification.getActorId())),
                    postTitles(List.of(notification)));
            var about = view.post() != null ? view.post() : view.summary();
            return new NotificationPush(notification.getId(), notification.getUserId(), view.label(),
                    view.actor() + " " + view.sentence() + (about == null || about.isBlank() ? "" : ": " + about),
                    notification.getLink());
        });
    }

    private NotificationView view(Notification notification, Map<Long, String> actors,
                                  Map<NotificationType, Map<Long, String>> titles) {
        return new NotificationView(notification.getId(), notification.getType().name(), notification.getType().label(),
                actorOf(notification, actors), notification.getType().sentence(),
                titles.getOrDefault(notification.getType(), Map.of()).get(notification.getTargetId()),
                notification.getSummary(), notification.getType().opensInMessageWindow(), notification.isRead(),
                displayTime.formatShort(notification.getCreatedAt()));
    }

    /** For each kind on the page that names a post: target id → post title. */
    private Map<NotificationType, Map<Long, String>> postTitles(List<Notification> page) {
        var targets = page.stream().filter(notification -> posts.containsKey(notification.getType())
                        && notification.getTargetId() != null)
                .collect(Collectors.groupingBy(Notification::getType,
                        Collectors.mapping(Notification::getTargetId, Collectors.toSet())));
        var titles = new EnumMap<NotificationType, Map<Long, String>>(NotificationType.class);
        targets.forEach((type, ids) -> titles.put(type, posts.get(type).titles(ids)));
        return titles;
    }

    private String actorOf(Notification notification, Map<Long, String> actors) {
        if (notification.getType().fromSite()) {
            return site.title();
        }
        var label = notification.getType().actorLabel();
        return label != null ? label : MemberDisplayNames.nameOf(actors, notification.getActorId());
    }

    /** The member's unread count as kept on their account (not counted). */
    public long unreadCount(Long memberId) {
        return counters.current(memberId).notifications();
    }

    /** Counts the member's unread notifications again (opening the list) and returns the count. */
    public long recountUnread(Long memberId) {
        return counters.sync(memberId).notifications();
    }
}
