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
import com.javaboard.service.message.BlockedMembers;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A member's notifications page (one names query, and one post-title query per kind that names a post
 * ({@link NotificationPosts}), per page) and unread count. For a member who blocked someone, by the same rule as a post's
 * page ({@link BlockedMembers}): the blocked member is not named and their comment's text is covered, in pushes too.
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
    private final BlockedMembers blockedMembers;
    private final Map<NotificationType, NotificationPosts> posts = new EnumMap<>(NotificationType.class);

    public NotificationQueryService(NotificationRepository notifications, MemberDisplayNames names, DisplayTime displayTime,
                                    List<NotificationPosts> posts, UnreadCounters counters, GeneralSiteSettings site,
                                    BlockedMembers blockedMembers) {
        this.blockedMembers = blockedMembers;
        this.site = site;
        this.counters = counters;
        this.notifications = notifications;
        this.names = names;
        this.displayTime = displayTime;
        posts.forEach(bean -> bean.types().forEach(type -> this.posts.put(type, bean)));
    }

    /** A notification as shown, with whose and which board's writing it quotes ({@code post} null: about no post). */
    public record Entry(NotificationView view, NotificationType type, Long actorId, NotificationPosts.Post post, String link) {
    }

    /** {@link #page} with what a reader other than the member's own screens needs to leave parts out (AI apps). */
    public record Entries(List<Entry> items, PageNavigation nav, long total, long unread) {
    }

    /** Page {@code page} (1-based; past the end shows the last page) of all of them or only the unread ones. */
    @Transactional(readOnly = true)
    public NotificationListView page(Long memberId, int page, NotificationFilter filter) {
        var entries = entries(memberId, page, filter);
        return new NotificationListView(entries.items().stream().map(Entry::view).toList(), entries.nav(), entries.total(),
                entries.unread(), filter.param());
    }

    /** The same page as {@link #page}, each notification with what it quotes. */
    @Transactional(readOnly = true)
    public Entries entries(Long memberId, int page, NotificationFilter filter) {
        var result = find(memberId, filter, PageRequest.of(PageNavigation.index(page), PAGE_SIZE, NEWEST_FIRST));
        if (result.getTotalPages() > 0 && result.getNumber() >= result.getTotalPages()) {
            result = find(memberId, filter, PageRequest.of(result.getTotalPages() - 1, PAGE_SIZE, NEWEST_FIRST));
        }
        var actors = actors(memberId, result.getContent());
        var about = posts(result.getContent());
        var items = result.getContent().stream().map(notification -> new Entry(view(notification, actors, about),
                notification.getType(), notification.getActorId(), post(notification, about), notification.getLink())).toList();
        var total = filter.unreadOnly() ? notifications.countByUserId(memberId) : result.getTotalElements();
        return new Entries(items, PageNavigation.of(result.getNumber() + 1, result.getTotalPages()),
                total, unreadCount(memberId));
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
            var view = view(notification, actors(notification.getUserId(), List.of(notification)),
                    posts(List.of(notification)));
            var about = view.post() != null ? view.post() : view.summary();
            return new NotificationPush(notification.getId(), notification.getUserId(), view.label(),
                    view.actor() + " " + view.sentence() + (about == null || about.isBlank() ? "" : ": " + about),
                    notification.getLink());
        });
    }

    /** The names of a page's actors, and which of them the member blocked. */
    private record Actors(Map<Long, String> names, Set<Long> blocked) {
    }

    private Actors actors(Long memberId, List<Notification> page) {
        var ids = page.stream().map(Notification::getActorId).toList();
        var blocked = blockedMembers.keysOf(memberId);
        return new Actors(names.of(ids), blocked.isEmpty() ? Set.of() : names.authors(ids).entrySet().stream()
                .filter(author -> BlockedMembers.hides(blocked, author.getValue().key())).map(Map.Entry::getKey)
                .collect(Collectors.toSet()));
    }

    private NotificationView view(Notification notification, Actors actors,
                                  Map<NotificationType, Map<Long, NotificationPosts.Post>> about) {
        var post = post(notification, about);
        boolean covered = notification.getType().quotesComment() && byBlocked(notification, actors);
        return new NotificationView(notification.getId(), notification.getType().name(), notification.getType().label(),
                actorOf(notification, actors, post), notification.getType().sentence(notification.getSummary()),
                post == null ? null : post.title(),
                covered ? BlockedMembers.COMMENT : notification.getType().namesSummary() ? null : notification.getSummary(), notification.getType().opensInMessageWindow(), notification.isRead(),
                displayTime.formatShort(notification.getCreatedAt()));
    }

    private static NotificationPosts.Post post(Notification notification,
                                               Map<NotificationType, Map<Long, NotificationPosts.Post>> about) {
        return about.getOrDefault(notification.getType(), Map.of()).get(notification.getTargetId());
    }

    /** For each kind on the page that names a post: target id → post. */
    private Map<NotificationType, Map<Long, NotificationPosts.Post>> posts(List<Notification> page) {
        var targets = page.stream().filter(notification -> posts.containsKey(notification.getType())
                        && notification.getTargetId() != null)
                .collect(Collectors.groupingBy(Notification::getType,
                        Collectors.mapping(Notification::getTargetId, Collectors.toSet())));
        var found = new EnumMap<NotificationType, Map<Long, NotificationPosts.Post>>(NotificationType.class);
        targets.forEach((type, ids) -> found.put(type, posts.get(type).posts(ids)));
        return found;
    }

    private static boolean byBlocked(Notification notification, Actors actors) {
        return notification.getActorId() != null && actors.blocked().contains(notification.getActorId());
    }

    private String actorOf(Notification notification, Actors actors, NotificationPosts.Post post) {
        if (notification.getType().fromSite()) {
            return site.title();
        }
        var label = notification.getType().actorLabel();
        if (label != null) {
            return label;
        }
        if (post != null && post.by() != null) {
            return post.by();
        }
        return byBlocked(notification, actors) ? BlockedMembers.NAME
                : MemberDisplayNames.nameOf(actors.names(), notification.getActorId());
    }

    /**
     * The member's unread notifications about what a post's page shows: these comments of it, and the post itself where
     * it is a reply to theirs.
     */
    @Transactional(readOnly = true)
    public List<Long> unreadAbout(Long memberId, Long articleId, Collection<Long> commentIds) {
        return notifications.findUnreadAbout(memberId, NotificationType.aboutComments(), commentIds,
                NotificationType.ARTICLE_REPLY, articleId, Limit.of(NotificationService.READ_AT_ONCE));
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
