package com.javaboard.service.errorlog;

import com.javaboard.service.modulelog.ModuleLogRecord;
import com.javaboard.service.modulelog.ModuleLogRouter;
import com.javaboard.service.modulelog.ModuleLogs;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.errorlog.NotFoundLog;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.repository.errorlog.NotFoundLogRepository;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts requests for addresses without any page (404) per client address and month (storage time zone) in memory,
 * with the last path and browser, and adds them to {@code not_found_logs} every
 * {@code javaboard.not-found.flush-interval} and when the server stops, so a crawler probing hundreds of addresses
 * costs no write per request. Past {@value #MAX_PENDING} addresses between two writes new ones are not counted (so a
 * flood from many addresses cannot fill memory). Those at a module's addresses are handed to the module
 * ({@link ModuleLogRouter}).
 */
@Component
public class NotFoundCounter implements MemoryQueue {

    static final int MAX_PENDING = 10_000;
    private static final Logger log = LoggerFactory.getLogger(NotFoundCounter.class);

    /** {@code module} is null for the site's own addresses. */
    private record Key(String ipAddress, LocalDate monthStart, ModuleLogs module) {
    }

    private record Hits(long count, String lastPath, String userAgent, Instant firstSeen, Instant lastSeen) {
        Hits plus(Hits later) {
            return new Hits(count + later.count, later.lastPath, later.userAgent, firstSeen, later.lastSeen);
        }
    }

    private final ConcurrentHashMap<Key, Hits> pending = new ConcurrentHashMap<>();
    private final QueueActivity activity = new QueueActivity();
    private final NotFoundLogRepository logs;
    private final UpdateOrInsert updateOrInsert;
    private final StorageTimeZone storageTimeZone;
    private final ModuleLogRouter modules;
    private final boolean scheduled;

    public NotFoundCounter(NotFoundLogRepository logs, UpdateOrInsert updateOrInsert, StorageTimeZone storageTimeZone,
                           ModuleLogRouter modules,
                           @Value("${javaboard.not-found.scheduled-flush:true}") boolean scheduled) {
        this.logs = logs;
        this.updateOrInsert = updateOrInsert;
        this.storageTimeZone = storageTimeZone;
        this.modules = modules;
        this.scheduled = scheduled;
    }

    /** Counts one request of the client for an address without a page. */
    public void count(HttpServletRequest request) {
        var origin = RequestOrigin.of(request, NotFoundLog.MAX_PATH, NotFoundLog.MAX_USER_AGENT);
        var key = new Key(origin.ipAddress(), LocalDate.now(storageTimeZone.zone()).withDayOfMonth(1),
                modules.of(request).orElse(null));
        if (pending.size() >= MAX_PENDING && !pending.containsKey(key)) {
            activity.dropped(1);
            return;
        }
        var now = Instant.now();
        pending.merge(key, new Hits(1, origin.path(), origin.userAgent(), now, now), Hits::plus);
    }

    @JobLabel("404 횟수 쓰기")
    @Scheduled(fixedDelayString = "${javaboard.not-found.flush-interval:60s}",
            initialDelayString = "${javaboard.not-found.flush-interval:60s}")
    public void tick() {
        if (scheduled) {
            flush();
        }
    }

    /** Writes every count kept so far; a failed write keeps the rest for the next time. */
    @PreDestroy
    public synchronized void flush() {
        long written = 0;
        for (var key : pending.keySet()) {
            var hits = pending.remove(key);
            if (hits == null) {
                continue;
            }
            if (key.module() != null) {
                modules.write(key.module(), new ModuleLogRecord(ModuleLogRecord.Kind.NOT_FOUND, "NOT_FOUND", null, true, 404,
                        null, hits.lastPath(), null, key.ipAddress(), hits.userAgent(), hits.count(), hits.lastSeen()));
                written++;
                continue;
            }
            try {
                updateOrInsert.apply(() -> logs.addHits(key.ipAddress(), key.monthStart(), hits.count(), hits.lastPath(),
                                hits.userAgent(), hits.lastSeen()),
                        () -> new NotFoundLog(key.ipAddress(), key.monthStart(), hits.count(), hits.lastPath(),
                                hits.userAgent(), hits.firstSeen(), hits.lastSeen()));
                written++;
            } catch (RuntimeException e) {
                pending.merge(key, hits, (kept, failed) -> failed.plus(kept));
                activity.wrote(written);
                activity.failed(e);
                log.warn("Could not write the not-found counts, kept for the next time: {}", e.toString());
                return;
            }
        }
        activity.wrote(written);
    }

    /** Addresses whose 404s are kept, not written yet (one row per address and month). */
    @Override
    public QueueStatus queueStatus() {
        return activity.status("404 횟수(주소별)", pending.size());
    }
}
