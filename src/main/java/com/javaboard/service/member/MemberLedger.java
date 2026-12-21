package com.javaboard.service.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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

    private static final Logger log = LoggerFactory.getLogger(MemberLedger.class);

    private final Path file;
    private final Duration keep;

    @Autowired
    public MemberLedger(EntityManagerFactory entityManagerFactory,
                        @Value("${javaboard.member.ledger-file:./member-ledger.tsv}") Path file,
                        @Value("${javaboard.member.ledger-days:30}") int days) {
        this(file, days);
        entityManagerFactory.unwrap(SessionFactoryImplementor.class).getEventListenerRegistry()
                .appendListeners(EventType.POST_UPDATE, new Listener());
    }

    /** A ledger that only reads and writes its file (Hibernate does not tell it about members). */
    MemberLedger(Path file, int days) {
        this.file = file;
        this.keep = Duration.ofDays(days);
    }

    /** The lines still kept, oldest first; unreadable lines are passed over. */
    public synchronized List<Entry> entries() {
        if (!Files.exists(file)) {
            return List.of();
        }
        try {
            var since = Instant.now().minus(keep);
            var entries = new ArrayList<Entry>();
            for (var line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                var entry = Entry.parse(line);
                if (entry != null && !entry.at().isBefore(since)) {
                    entries.add(entry);
                }
            }
            return entries;
        } catch (IOException e) {
            log.warn("Could not read the member ledger {}: {}", file, e.getClass().getName());
            return List.of();
        }
    }

    /** Drops the lines older than the backups; returns how many stay. */
    public synchronized int prune() {
        var kept = entries();
        if (!Files.exists(file)) {
            return 0;
        }
        try {
            Files.write(file, kept.stream().map(Entry::line).toList(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.warn("Could not prune the member ledger {}: {}", file, e.getClass().getName());
        }
        return kept.size();
    }

    synchronized void append(Entry entry) {
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Files.writeString(file, entry.line() + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            // The withdrawal itself is done; only a restore could miss it.
            log.warn("Could not note member {} in the member ledger {}: {}", entry.memberId(), file, e.getClass().getName());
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
