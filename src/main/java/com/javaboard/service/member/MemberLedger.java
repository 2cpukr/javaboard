package com.javaboard.service.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.service.system.AdminAlerts;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.event.spi.EventType;
import org.hibernate.event.spi.PostUpdateEvent;
import org.hibernate.event.spi.PostUpdateEventListener;
import org.hibernate.persister.entity.EntityPersister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A file outside the database ({@code javaboard.member.ledger-file}) that notes each withdrawal, restore and purge: only the
 * member's number, which of the two and when (design review 04 S11). A database restored from a backup has members
 * who withdrew or were purged after that backup back as they were; on start-up {@link MemberLedgerReplay} reads this
 * file and does it again. Lines older than the backups ({@code javaboard.member.ledger-days}, 30) are dropped, so the
 * file never holds more than the backups do.
 *
 * <p>Every way a member leaves is seen, whoever wrote it, because Hibernate tells this class when a {@link User} row
 * turns WITHDRAWN or gets its purge time; the line is written once that transaction commits.
 */
@Component
public class MemberLedger {

    /** What happened to the member. */
    public enum Kind { WITHDRAWN, PURGED, RESTORED }

    /** One line: the member's number, what happened, when. */
    public record Entry(Instant at, long memberId, Kind kind) {

        String line() {
            return at.getEpochSecond() + "\t" + memberId + "\t" + kind;
        }

        static Entry parse(String line) {
            var parts = line.split("\t");
            if (parts.length != 3) {
                return null;
            }
            try {
                return new Entry(Instant.ofEpochSecond(Long.parseLong(parts[0])), Long.parseLong(parts[1]),
                        Kind.valueOf(parts[2]));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    /** The file as read: the entries still kept, how many lines could not be read and how many are too old. */
    public record Lines(List<Entry> entries, int unreadable, int old) {
    }

    /** The kind of the admin alert when noting, reading or doing again went wrong. */
    static final String ALERT_KIND = "MEMBER_LEDGER";
    private static final Logger log = LoggerFactory.getLogger(MemberLedger.class);

    private final Path file;
    private final Duration keep;
    private final AdminAlerts alerts;

    @Autowired
    public MemberLedger(EntityManagerFactory entityManagerFactory,
                        @Value("${javaboard.member.ledger-file:./member-ledger.tsv}") Path file,
                        @Value("${javaboard.member.ledger-days:30}") int days,
                        AdminAlerts alerts) {
        this(file, days, alerts);
        entityManagerFactory.unwrap(SessionFactoryImplementor.class).getEventListenerRegistry()
                .appendListeners(EventType.POST_UPDATE, new Listener());
    }

    /** A ledger that only reads and writes its file (Hibernate does not tell it about members). */
    MemberLedger(Path file, int days, AdminAlerts alerts) {
        this.file = file;
        this.keep = Duration.ofDays(days);
        this.alerts = alerts;
    }

    /** The lines still kept, oldest first; {@link UncheckedIOException} when the file is there but cannot be read. */
    public List<Entry> entries() {
        return read().entries();
    }

    /** What the file holds; {@link UncheckedIOException} when it is there but cannot be read. */
    public synchronized Lines read() {
        try {
            if (!Files.exists(file)) {
                return new Lines(List.of(), 0, 0);
            }
            var since = Instant.now().minus(keep);
            var entries = new ArrayList<Entry>();
            int unreadable = 0;
            int old = 0;
            // The lines are ASCII; read byte by byte, so that a broken one spoils only itself.
            for (var line : Files.readAllLines(file, StandardCharsets.ISO_8859_1)) {
                var entry = Entry.parse(line);
                if (entry == null) {
                    unreadable++;
                } else if (entry.at().isBefore(since)) {
                    old++;
                } else {
                    entries.add(entry);
                }
            }
            return new Lines(entries, unreadable, old);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the member ledger", e);
        }
    }

    /**
     * Drops the lines older than the backups, and the unreadable ones; returns what the file held. The file is written
     * beside and put in place whole. When it cannot be read or written it stays as it is ({@link UncheckedIOException}).
     */
    public synchronized Lines prune() {
        var lines = read();
        if (lines.unreadable() == 0 && lines.old() == 0) {
            return lines;
        }
        try {
            var target = file.toRealPath();
            var next = target.resolveSibling(target.getFileName() + ".new");
            try {
                Files.write(next, lines.entries().stream().map(Entry::line).toList(), StandardCharsets.ISO_8859_1);
                Files.move(next, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(next);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not prune the member ledger", e);
        }
        return lines;
    }

    synchronized void append(Entry entry) {
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Files.writeString(file, entry.line() + "\n", StandardCharsets.ISO_8859_1,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            // The withdrawal itself is done; only a restore could miss it.
            log.warn("Could not note member {} in the member ledger {}: {}", entry.memberId(), file, e.getClass().getName());
            alerts.raise(ALERT_KIND, "write", "탈퇴·파기 기록을 쓰지 못함", "탈퇴·완전 삭제·복구는 끝났지만 기록 파일에 적지 못했습니다. "
                    + "이대로 DB를 백업에서 되살리면 그 회원은 자동으로 다시 처리되지 않습니다. JAVABOARD_MEMBER_LEDGER_FILE이 가리키는 "
                    + "파일의 권한과 디스크 공간을 확인하세요. 회원 번호는 서버 로그에 있습니다.");
        }
    }

    private void afterCommit(Entry entry) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    append(entry);
                }
            });
        } else {
            append(entry);
        }
    }

    private final class Listener implements PostUpdateEventListener {

        @Override
        public void onPostUpdate(PostUpdateEvent event) {
            if (!(event.getEntity() instanceof User user) || event.getOldState() == null) {
                return;
            }
            var names = Arrays.asList(event.getPersister().getPropertyNames());
            var oldState = event.getOldState();
            int status = names.indexOf("status");
            int purgedAt = names.indexOf("purgedAt");
            if (purgedAt >= 0 && oldState[purgedAt] == null && user.getPurgedAt() != null) {
                afterCommit(new Entry(user.getPurgedAt(), user.getId(), Kind.PURGED));
            } else if (status >= 0 && oldState[status] != MemberStatus.WITHDRAWN && user.getStatus() == MemberStatus.WITHDRAWN) {
                var at = user.getWithdrawnAt() != null ? user.getWithdrawnAt() : Instant.now();
                afterCommit(new Entry(at, user.getId(), Kind.WITHDRAWN));
            } else if (status >= 0 && oldState[status] == MemberStatus.WITHDRAWN && user.getStatus() != MemberStatus.WITHDRAWN) {
                // Restored before its purge: a later start-up must not withdraw the member again.
                afterCommit(new Entry(Instant.now(), user.getId(), Kind.RESTORED));
            }
        }

        @Override
        public boolean requiresPostCommitHandling(EntityPersister persister) {
            return false;
        }
    }
}
