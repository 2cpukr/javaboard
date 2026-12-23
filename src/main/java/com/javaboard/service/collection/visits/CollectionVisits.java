package com.javaboard.service.collection.visits;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.collection.CollectionVisitStat;
import com.javaboard.domain.collection.CollectionVisitStat.Kind;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.repository.collection.CollectionVisitStatRepository;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.service.mail.SiteAddress;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.service.visitor.SearchBot;
import com.javaboard.service.visitor.SeenToday;
import com.javaboard.service.visitor.VisitorAgent;
import com.javaboard.service.visitor.VisitorIdentity;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Counts who comes to members' collections, for {@link CollectionVisitStats}: a person once a day for the collection and
 * once for each post opened from it, a robot at every request; the member's own visits never. Who already came today is
 * remembered in this server's memory only (hashed), so nothing about a visitor is stored; after a restart a person may
 * count once more. The numbers are added up in memory and written every {@code javaboard.collection.visits.flush-interval}
 * (default 10s) and when the server stops.
 */
@Service
public class CollectionVisits implements MemoryQueue {

    /** Beyond this many a day, a repeat counts again. */
    private static final int MAX_REMEMBERED = 100_000;
    /** Sites kept apart for a collection in a day; a Referer can say anything, so the table must not grow by it. */
    static final int MAX_SOURCES = 50;
    private static final Logger log = LoggerFactory.getLogger(CollectionVisits.class);

    private final CollectionVisitStatRepository stats;
    private final UpdateOrInsert updateOrInsert;
    private final StorageTimeZone storageTimeZone;
    private final SiteAddress siteAddress;
    private final boolean scheduled;
    private final SeenToday seen = new SeenToday(MAX_REMEMBERED);
    private final ConcurrentHashMap<Counter, Long> pending = new ConcurrentHashMap<>();
    private final QueueActivity activity = new QueueActivity();
    private volatile Sources sources = new Sources(LocalDate.MIN, new HashMap<>());

    private record Counter(Long collectionId, LocalDate day, Kind kind, String name, Long articleId) {
    }

    private record Sources(LocalDate day, Map<Long, HashSet<String>> ofCollections) {
    }

    public CollectionVisits(CollectionVisitStatRepository stats, UpdateOrInsert updateOrInsert,
                            StorageTimeZone storageTimeZone, SiteAddress siteAddress,
                            @Value("${javaboard.collection.visits.scheduled-flush:true}") boolean scheduled) {
        this.stats = stats;
        this.updateOrInsert = updateOrInsert;
        this.storageTimeZone = storageTimeZone;
        this.siteAddress = siteAddress;
        this.scheduled = scheduled;
    }

    LocalDate today() {
        return LocalDate.now(storageTimeZone.zone());
    }

    /** The collection's own page was opened. */
    public void page(PostCollection collection, HttpServletRequest request, Authentication authentication) {
        count(collection, 0L, request, authentication);
    }

    /** A post was opened from the collection. */
    public void post(PostCollection collection, Long articleId, HttpServletRequest request, Authentication authentication) {
        count(collection, articleId, request, authentication);
    }

    private void count(PostCollection collection, Long articleId, HttpServletRequest request, Authentication authentication) {
        var today = today();
        var id = collection.getId();
        var agent = request.getHeader(HttpHeaders.USER_AGENT);
        if (VisitorAgent.isRobot(agent)) {
            var bot = SearchBot.of(agent).name();
            add(new Counter(id, today, Kind.BOT, bot, 0L));
            if (articleId != 0) {
                add(new Counter(id, today, Kind.POST_BOT, bot, articleId));
            }
            return;
        }
        var visitor = VisitorIdentity.of(request, authentication).orElseThrow();
        if (collection.getMemberId().equals(visitor.userId())) {
            return;
        }
        if (first(today, id + ":" + visitor.key())) {
            add(new Counter(id, today, Kind.PEOPLE, "", 0L));
            add(new Counter(id, today, Kind.SOURCE, source(id, today, request), 0L));
        }
        if (articleId != 0 && first(today, id + ":" + articleId + ":" + visitor.key())) {
            add(new Counter(id, today, Kind.POST, "", articleId));
        }
    }

    private boolean first(LocalDate today, String key) {
        if (seen.contains(today, key)) {
            return false;
        }
        seen.remember(today, key);
        return true;
    }

    private String source(Long collectionId, LocalDate today, HttpServletRequest request) {
        var source = VisitSource.of(request.getHeader(HttpHeaders.REFERER), siteAddress.of(request));
        if (source.equals(VisitSource.UNKNOWN) || source.equals(VisitSource.HERE)) {
            return source;
        }
        synchronized (pending) {
            if (!sources.day().equals(today)) {
                sources = new Sources(today, new HashMap<>());
            }
            var known = sources.ofCollections().computeIfAbsent(collectionId, id -> new HashSet<>());
            return known.contains(source) || known.size() < MAX_SOURCES && known.add(source) ? source : VisitSource.REST;
        }
    }

    private void add(Counter counter) {
        pending.merge(counter, 1L, Long::sum);
    }

    @JobLabel("글 모음 방문 수 쓰기")
    @Scheduled(fixedDelayString = "${javaboard.collection.visits.flush-interval:10s}",
            initialDelayString = "${javaboard.collection.visits.flush-interval:10s}")
    public void tick() {
        if (scheduled) {
            flush();
        }
    }

    /** Adds what was counted so far to the days' rows; a failed write keeps it for the next time. */
    @PreDestroy
    public synchronized void flush() {
        var taken = new HashMap<Counter, Long>();
        for (var counter : List.copyOf(pending.keySet())) {
            taken.put(counter, pending.remove(counter));
        }
        if (taken.isEmpty()) {
            activity.wrote(0);
            return;
        }
        try {
            // A purged member's collection is gone, and its rows could never be written.
            var there = new HashSet<>(stats.findCollections(taken.keySet().stream().map(Counter::collectionId)
                    .collect(Collectors.toSet())));
            taken.keySet().removeIf(counter -> !there.contains(counter.collectionId()));
            updateOrInsert.applyAll(taken.entrySet(), entry -> update(entry.getKey(), entry.getValue()),
                    entry -> row(entry.getKey(), entry.getValue()));
            activity.wrote(taken.size());
        } catch (RuntimeException e) {
            taken.forEach((counter, visits) -> pending.merge(counter, visits, Long::sum));
            activity.failed(e);
            log.warn("Could not write visits to collections, kept for the next time: {}", e.toString());
        }
    }

    private int update(Counter counter, long visits) {
        return stats.add(counter.collectionId(), counter.day(), counter.kind(), counter.articleId(), counter.name(), visits);
    }

    private static CollectionVisitStat row(Counter counter, long visits) {
        return new CollectionVisitStat(counter.collectionId(), counter.day(), counter.kind(), counter.name(),
                counter.articleId(), visits);
    }

    @Override
    public QueueStatus queueStatus() {
        return activity.status("글 모음 방문 수", pending.size());
    }
}
