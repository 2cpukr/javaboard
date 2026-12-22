package com.javaboard.service.member;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.member.UserRepository.Joined;
import com.javaboard.service.system.JobLabel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

/**
 * On start-up, does again what the {@link MemberLedger} notes but the database does not show (a database restored
 * from a backup: members who withdrew or were purged since are back), then purges the members whose waiting days
 * ended while the server was off ({@link MemberAutoPurge}). Once a day it drops the ledger's lines older than the
 * backups. Design review 04 S11.
 */
@Component
public class MemberLedgerReplay {

    private static final Logger log = LoggerFactory.getLogger(MemberLedgerReplay.class);

    private final MemberLedger ledger;
    private final MemberPurgeService purges;
    private final MemberAutoPurge autoPurge;
    private final NewTransaction transaction;
    private final UserRepository users;

    public MemberLedgerReplay(MemberLedger ledger, MemberPurgeService purges, MemberAutoPurge autoPurge,
                              NewTransaction transaction, UserRepository users) {
        this.ledger = ledger;
        this.purges = purges;
        this.autoPurge = autoPurge;
        this.transaction = transaction;
        this.users = users;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStart() {
        int redone = replay();
        if (redone > 0) {
            log.warn("Did again {} withdrawals or purges the database had lost (restored from a backup?)", redone);
        }
        autoPurge.purgeDue();
    }

    /** Withdraws and purges again the members the ledger notes but the database does not; returns how many. */
    public int replay() {
        // The latest line per member: a purge covers everything before it and stays, a restore undoes the withdrawal
        // before it, and a withdrawal after a restore counts again.
        var last = new LinkedHashMap<Long, MemberLedger.Entry>();
        for (var entry : linesOfMembersHere()) {
            last.merge(entry.memberId(), entry, (before, after) -> before.kind() == MemberLedger.Kind.PURGED ? before : after);
        }
        int redone = 0;
        for (var entry : last.values()) {
            if (entry.kind() == MemberLedger.Kind.RESTORED) {
                continue;
            }
            try {
                if (transaction.get(() -> purges.redo(entry.memberId(), entry.at(), entry.kind() == MemberLedger.Kind.PURGED))) {
                    redone++;
                }
            } catch (RuntimeException e) {
                log.warn("Doing member {} again from the ledger failed: {}", entry.memberId(), e.getClass().getName());
            }
        }
        return redone;
    }

    /**
     * The ledger's lines about members the database has. A restored database gives the numbers of those who joined
     * after the backup out again, so a line from before the member joined is about someone else and is passed over
     * (the ledger keeps whole seconds).
     */
    private List<MemberLedger.Entry> linesOfMembersHere() {
        var entries = ledger.entries();
        if (entries.isEmpty()) {
            return entries;
        }
        var joined = users.findJoined(entries.stream().map(MemberLedger.Entry::memberId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Joined::getId, Joined::getCreatedAt));
        return entries.stream().filter(entry -> {
            var since = joined.get(entry.memberId());
            return since != null && !entry.at().isBefore(since.truncatedTo(ChronoUnit.SECONDS));
        }).toList();
    }

    @JobLabel("탈퇴·파기 기록 정리")
    @Scheduled(cron = "${javaboard.member.ledger-prune-cron:0 25 4 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public void prune() {
        ledger.prune();
    }
}
