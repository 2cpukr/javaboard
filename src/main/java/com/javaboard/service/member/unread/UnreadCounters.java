package com.javaboard.service.member.unread;

import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.CheckedAccount;
import com.javaboard.service.member.MemberSignedInEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A member's unread notification and message counts, kept on their account ({@code users.unread_*}, V53) so that pages
 * read two numbers instead of counting: the modules raise and lower them in the same transaction as the change
 * ({@link #add}, one atomic UPDATE of the member's row, never below 0), and they are set again from real counts
 * ({@link UnreadSource}) when a member signs in and the last time is older than {@link UnreadSettings#syncHours()},
 * when they open a list, and on the first page after the counts were added. A page reads them once per request.
 */
@Service
public class UnreadCounters {

    private static final Logger log = LoggerFactory.getLogger(UnreadCounters.class);
    private static final String REQUEST_KEY = UnreadCounters.class.getName() + ".";
    /** Set once this request changed the member's counts: what the session check read before is then out of date. */
    private static final String CHANGED_KEY = UnreadCounters.class.getName() + ".changed.";

    private final UserRepository users;
    private final Map<UnreadKind, UnreadSource> sources = new EnumMap<>(UnreadKind.class);
    private final UnreadSettings settings;
    private final NewTransaction transaction;

    public UnreadCounters(UserRepository users, List<UnreadSource> sources, UnreadSettings settings,
                          NewTransaction transaction) {
        this.users = users;
        this.transaction = transaction;
        this.settings = settings;
        sources.forEach(source -> this.sources.put(source.kind(), source));
    }

    /** The member's counts as kept (counted for real the first time); read once per request. */
    public UnreadCounts current(Long userId) {
        var request = RequestContextHolder.getRequestAttributes();
        if (request != null && request.getAttribute(REQUEST_KEY + userId, RequestAttributes.SCOPE_REQUEST)
                instanceof UnreadCounts cached) {
            return cached;
        }
        // The session check read the counts with the account (CheckedAccount), unless this request changed them since.
        var counts = request != null && request.getAttribute(CHANGED_KEY + userId, RequestAttributes.SCOPE_REQUEST) == null
                ? CheckedAccount.countersOf(userId).filter(read -> read.unreadSyncedAt() != null)
                        .map(read -> new UnreadCounts(read.unreadNotifications(), read.unreadMessages()))
                        .orElseGet(() -> read(userId))
                : read(userId);
        if (request != null) {
            request.setAttribute(REQUEST_KEY + userId, counts, RequestAttributes.SCOPE_REQUEST);
        }
        return counts;
    }

    /** Raises (or with a negative {@code delta} lowers) one count, in the caller's transaction. */
    @Transactional
    public void add(Long userId, UnreadKind kind, int delta) {
        if (userId == null || delta == 0) {
            return;
        }
        var request = RequestContextHolder.getRequestAttributes();
        if (request != null) {
            request.setAttribute(CHANGED_KEY + userId, Boolean.TRUE, RequestAttributes.SCOPE_REQUEST);
        }
        if (kind == UnreadKind.NOTIFICATION) {
            users.addUnreadNotifications(userId, delta);
        } else {
            users.addUnreadMessages(userId, delta);
        }
        forget(userId);
    }

    /**
     * Lowers one count for each unread item removed or read at once: {@code owners} holds the member of each such item (a
     * member once per item), in the caller's transaction; in id order, so two at once cannot wait for each other.
     */
    @Transactional
    public void removed(UnreadKind kind, java.util.Collection<Long> owners) {
        var byMember = new java.util.TreeMap<Long, Integer>();
        owners.forEach(userId -> byMember.merge(userId, 1, Integer::sum));
        byMember.forEach((userId, count) -> add(userId, kind, -count));
    }

    /** Sets one count to 0 (everything of that kind was removed), in the caller's transaction. */
    @Transactional
    public void clear(Long userId, UnreadKind kind) {
        add(userId, kind, -Integer.MAX_VALUE);
    }

    /**
     * Sets both counts again from real counts and returns them, in a transaction of its own (so a page's read-only
     * transaction can ask for it).
     */
    public UnreadCounts sync(Long userId) {
        var counts = transaction.get(() -> {
            int notifications = (int) count(UnreadKind.NOTIFICATION, userId);
            int messages = (int) count(UnreadKind.MESSAGE, userId);
            users.setUnread(userId, notifications, messages, Instant.now());
            return new UnreadCounts(notifications, messages);
        });
        var request = RequestContextHolder.getRequestAttributes();
        if (request != null) {
            request.setAttribute(REQUEST_KEY + userId, counts, RequestAttributes.SCOPE_REQUEST);
        }
        return counts;
    }

    /** At sign-in: sets the counts again when they were last counted longer ago than the setting. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSignedIn(MemberSignedInEvent event) {
        try {
            var row = users.findUnread(event.userId());
            if (!row.isEmpty() && stale((Instant) row.getFirst()[2])) {
                sync(event.userId());
            }
        } catch (RuntimeException e) {
            log.warn("Unread counts were not counted again at sign-in: {}", e.getClass().getSimpleName());
        }
    }

    private UnreadCounts read(Long userId) {
        var row = users.findUnread(userId);
        if (row.isEmpty()) {
            return new UnreadCounts(0, 0);
        }
        var values = row.getFirst();
        if (values[2] == null) {
            return sync(userId);
        }
        return new UnreadCounts(((Number) values[0]).longValue(), ((Number) values[1]).longValue());
    }

    private boolean stale(Instant syncedAt) {
        return syncedAt == null || syncedAt.isBefore(Instant.now().minus(Duration.ofHours(settings.syncHours())));
    }

    private long count(UnreadKind kind, Long userId) {
        var source = sources.get(kind);
        return source == null ? 0 : source.count(userId);
    }

    private static void forget(Long userId) {
        var request = RequestContextHolder.getRequestAttributes();
        if (request != null) {
            request.removeAttribute(REQUEST_KEY + userId, RequestAttributes.SCOPE_REQUEST);
        }
    }
}
