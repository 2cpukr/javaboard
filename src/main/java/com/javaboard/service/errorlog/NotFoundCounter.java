package com.javaboard.service.errorlog;

import com.javaboard.security.AdminArea;
import com.javaboard.service.modulelog.ModuleLogRecord;
import com.javaboard.service.modulelog.ModuleLogRouter;
import com.javaboard.service.modulelog.ModuleLogs;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.PendingCounts;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.errorlog.NotFoundLog;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.repository.errorlog.NotFoundLogRepository;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/**
 * Counts requests for addresses without any page (404) and for pages the account may not open (403), the admin area's
 * apart, per client address and day (storage time zone) in memory, with the last path and browser, and adds them to
 * {@code not_found_logs} every {@code javaboard.not-found.flush-interval} and when the server stops, so a crawler
 * probing hundreds of addresses costs no write per request. Past {@value #MAX_PENDING} addresses between two writes new ones are not counted (so a
 * flood from many addresses cannot fill memory). The 404s at a module's addresses are handed to the module
 * ({@link ModuleLogRouter}); its 403s it gets one by one with the security log's refusals.
 */
@Component
public class NotFoundCounter implements MemoryQueue {

    static final int MAX_PENDING = 10_000;

    /** {@code module} is null for the site's own addresses. */
    private record Key(String ipAddress, LocalDate day, RefusedKind kind, ModuleLogs module) {
    }

    private record Hits(long count, String lastPath, String userAgent, Instant firstSeen, Instant lastSeen) {
        Hits plus(Hits later) {
            return new Hits(count + later.count, later.lastPath, later.userAgent, firstSeen, later.lastSeen);
        }
    }

    private final QueueActivity activity = new QueueActivity();
    private final PendingCounts<Key, Hits> pending = new PendingCounts<>("not-found counts", 1,
            PendingCounts.AfterFailure.STOP, Hits::plus, activity, this::write);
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
        count(request, AdminArea.contains(AdminArea.path(request)));
    }

    /** Counts one request for the admin area answered as if it had no page there ({@code AdminGateFilter}). */
    public void countAdmin(HttpServletRequest request) {
        count(request, true);
    }

    /** Counts one request for a page the signed-in account may not open. */
    public void countForbidden(HttpServletRequest request) {
        if (modules.of(request).isEmpty()) {
            add(request, RefusedKind.of(403, AdminArea.contains(AdminArea.path(request))), null);
        }
    }

    private void count(HttpServletRequest request, boolean adminArea) {
        add(request, RefusedKind.of(404, adminArea), modules.of(request).orElse(null));
    }

    private void add(HttpServletRequest request, RefusedKind kind, ModuleLogs module) {
        var origin = RequestOrigin.of(request, NotFoundLog.MAX_PATH, NotFoundLog.MAX_USER_AGENT);
        var key = new Key(origin.ipAddress(), LocalDate.now(storageTimeZone.zone()), kind, module);
        if (!pending.hasRoom(key, MAX_PENDING)) {
            activity.dropped(1);
            return;
        }
        var now = Instant.now();
        pending.add(key, new Hits(1, origin.path(), origin.userAgent(), now, now));
    }

    @JobLabel("404·403 횟수 쓰기")
    @Scheduled(fixedDelayString = "${javaboard.not-found.flush-interval:60s}",
            initialDelayString = "${javaboard.not-found.flush-interval:60s}")
    public void tick() {
        if (scheduled) {
            flush();
        }
    }

    /** Writes every count kept so far; a failed write keeps the rest for the next time. */
    @PreDestroy
    public void flush() {
        pending.flush();
    }

    private long write(Map<Key, Hits> addresses) {
        addresses.forEach(this::write);
        return addresses.size();
    }

    private void write(Key key, Hits hits) {
        if (key.module() != null) {
            modules.write(key.module(), new ModuleLogRecord(ModuleLogRecord.Kind.NOT_FOUND, "NOT_FOUND", null, true, 404,
                    null, hits.lastPath(), null, key.ipAddress(), hits.userAgent(), hits.count(), hits.lastSeen()));
            return;
        }
        updateOrInsert.apply(() -> logs.addHits(key.ipAddress(), key.day(), key.kind().status(),
                        key.kind().adminArea(), hits.count(), hits.lastPath(), hits.userAgent(), hits.lastSeen()),
                () -> new NotFoundLog(key.ipAddress(), key.day(), key.kind().status(), key.kind().adminArea(),
                        hits.count(), hits.lastPath(), hits.userAgent(), hits.firstSeen(), hits.lastSeen()));
    }

    /** Addresses whose 404s and 403s are kept, not written yet (one row per address, day and list). */
    @Override
    public QueueStatus queueStatus() {
        return activity.status("404·403 횟수(주소별)", pending.size());
    }
}
