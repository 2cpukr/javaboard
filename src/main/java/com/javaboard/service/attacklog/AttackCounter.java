package com.javaboard.service.attacklog;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.attacklog.AttackKind;
import com.javaboard.domain.attacklog.AttackLog;
import com.javaboard.repository.attacklog.AttackLogRepository;
import com.javaboard.repository.common.UpdateOrInsert;
import com.javaboard.security.AdminArea;
import com.javaboard.service.modulelog.ModuleLogRecord;
import com.javaboard.service.modulelog.ModuleLogRouter;
import com.javaboard.service.modulelog.ModuleLogs;
import com.javaboard.service.system.JobLabel;
import com.javaboard.service.system.MemoryQueue;
import com.javaboard.service.system.PendingCounts;
import com.javaboard.service.system.QueueActivity;
import com.javaboard.service.system.QueueStatus;
import com.javaboard.service.visitor.VisitorAgent;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

/**
 * Counts the requests that look like attacks ({@link AttackSigns}) per client address, day (storage time zone) and
 * kind in memory, with the last one, and adds them to {@code attack_logs} every
 * {@code javaboard.attack-log.flush-interval} and when the server stops, so an attack of thousands of requests is a few
 * rows. Past {@value #MAX_PENDING} of them between two writes new ones are not counted (a flood from many addresses
 * cannot fill memory). Those at a module's addresses are handed to the module ({@link ModuleLogRouter}).
 */
@Component
public class AttackCounter implements MemoryQueue {

    static final int MAX_PENDING = 10_000;

    /** {@code module} is null for the site's own addresses. */
    private record Key(String ipAddress, LocalDate day, AttackKind kind, ModuleLogs module) {
    }

    private record Hits(long count, String lastRequest, String userAgent, Instant firstSeen, Instant lastSeen) {
        Hits plus(Hits later) {
            return new Hits(count + later.count, later.lastRequest, later.userAgent, firstSeen, later.lastSeen);
        }
    }

    private final QueueActivity activity = new QueueActivity();
    private final PendingCounts<Key, Hits> pending = new PendingCounts<>("attack counts", 1,
            PendingCounts.AfterFailure.STOP, Hits::plus, activity, this::write);
    private final AttackLogRepository logs;
    private final UpdateOrInsert updateOrInsert;
    private final StorageTimeZone storageTimeZone;
    private final ModuleLogRouter modules;
    private final boolean scheduled;

    public AttackCounter(AttackLogRepository logs, UpdateOrInsert updateOrInsert, StorageTimeZone storageTimeZone,
                         ModuleLogRouter modules,
                         @Value("${javaboard.attack-log.scheduled-flush:true}") boolean scheduled) {
        this.logs = logs;
        this.updateOrInsert = updateOrInsert;
        this.storageTimeZone = storageTimeZone;
        this.modules = modules;
        this.scheduled = scheduled;
    }

    /** Counts the request if it looks like an attack; what it is answered does not depend on it. */
    public void look(HttpServletRequest request) {
        var agent = request.getHeader(HttpHeaders.USER_AGENT);
        var attack = AttackSigns.in(AdminArea.path(request), request.getQueryString(), agent,
                request.getHeader(HttpHeaders.REFERER)).orElse(null);
        if (attack == null) {
            return;
        }
        var key = new Key(request.getRemoteAddr(), LocalDate.now(storageTimeZone.zone()), attack.kind(),
                modules.of(request).orElse(null));
        if (!pending.hasRoom(key, MAX_PENDING)) {
            activity.dropped(1);
            return;
        }
        var now = Instant.now();
        pending.add(key, new Hits(1, attack.request(), VisitorAgent.forStorage(agent, AttackLog.MAX_USER_AGENT), now, now));
    }

    @JobLabel("공격 시도 횟수 쓰기")
    @Scheduled(fixedDelayString = "${javaboard.attack-log.flush-interval:60s}",
            initialDelayString = "${javaboard.attack-log.flush-interval:60s}")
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

    private long write(Map<Key, Hits> attacks) {
        attacks.forEach(this::write);
        return attacks.size();
    }

    private void write(Key key, Hits hits) {
        if (key.module() != null) {
            modules.write(key.module(), new ModuleLogRecord(ModuleLogRecord.Kind.ATTACK, key.kind().name(),
                    hits.lastRequest(), true, null, null, null, null, key.ipAddress(), hits.userAgent(), hits.count(),
                    hits.lastSeen()));
            return;
        }
        updateOrInsert.apply(() -> logs.addHits(key.ipAddress(), key.day(), key.kind(), hits.count(), hits.lastRequest(),
                        hits.userAgent(), hits.lastSeen()),
                () -> new AttackLog(key.ipAddress(), key.day(), key.kind(), hits.count(), hits.lastRequest(),
                        hits.userAgent(), hits.firstSeen(), hits.lastSeen()));
    }

    /** Attacks kept, not written yet (one row per address, day and kind). */
    @Override
    public QueueStatus queueStatus() {
        return activity.status("공격 시도 횟수(주소별)", pending.size());
    }
}
