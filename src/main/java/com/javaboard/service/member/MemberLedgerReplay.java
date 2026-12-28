package com.javaboard.service.member;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.member.UserRepository.Joined;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.JobLabel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.UncheckedIOException;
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
    private final AdminAlerts alerts;

    public MemberLedgerReplay(MemberLedger ledger, MemberPurgeService purges, MemberAutoPurge autoPurge,
                              NewTransaction transaction, UserRepository users, AdminAlerts alerts) {
        this.ledger = ledger;
        this.purges = purges;
        this.autoPurge = autoPurge;
        this.transaction = transaction;
        this.users = users;
        this.alerts = alerts;
    }

    /** What {@link #replay} found: members noted, done again, not done, and lines it could not read. */
    public record Result(int members, int redone, int failed, int unreadable) {
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStart() {
        try {
            var result = replay();
            // Always one line, so that whoever restored a backup sees that the ledger was read and nothing is left.
            log.info("Member ledger: {} members noted, {} withdrawn or purged again, {} failed, {} unreadable lines",
                    result.members(), result.redone(), result.failed(), result.unreadable());
            if (result.failed() > 0) {
                alerts.raise(MemberLedger.ALERT_KIND, "redo", "탈퇴·파기를 다시 하지 못한 회원이 있음", "백업에서 되살아난 회원 "
                        + result.failed() + "명을 다시 탈퇴·완전 삭제하지 못했습니다. 서버 로그에서 까닭을 확인하고 서버를 다시 켜면 "
                        + "남은 회원만 다시 합니다.");
            }
            tellUnreadable(result.unreadable());
        } catch (UncheckedIOException e) {
            log.error("Member ledger: could not be read: {}", e.getCause().getClass().getName());
            alerts.raise(MemberLedger.ALERT_KIND, "read", "탈퇴·파기 기록을 읽지 못함", "서버가 켜질 때 기록 파일을 읽지 못했습니다. "
                    + "DB를 백업에서 되살렸다면 그 뒤에 탈퇴하거나 완전 삭제한 회원이 그대로 있을 수 있습니다. "
                    + "JAVABOARD_MEMBER_LEDGER_FILE이 가리키는 파일의 권한을 확인하고 서버를 다시 켜세요.");
        }
        autoPurge.purgeDue();
    }

    private void tellUnreadable(int lines) {
        if (lines > 0) {
            alerts.raise(MemberLedger.ALERT_KIND, "lines", "탈퇴·파기 기록에 읽지 못하는 줄이 있음", "기록 파일에서 " + lines
                    + "줄을 읽지 못해 건너뛰었습니다. 나머지 줄은 그대로 씁니다. 디스크에 문제가 없는지 확인하세요. "
                    + "읽지 못하는 줄은 매일 새벽 정리할 때 뺍니다.");
        }
    }

    /**
     * Withdraws and purges again the members the ledger notes but the database does not. A member that fails is left
     * for the next start.
     */
    public Result replay() {
        var lines = ledger.read();
        // The latest line per member: a purge covers everything before it and stays, a restore undoes the withdrawal
        // before it, and a withdrawal after a restore counts again.
        var last = new LinkedHashMap<Long, MemberLedger.Entry>();
        for (var entry : linesOfMembersHere(lines.entries())) {
            last.merge(entry.memberId(), entry, (before, after) -> before.kind() == MemberLedger.Kind.PURGED ? before : after);
        }
        last.values().removeIf(entry -> entry.kind() == MemberLedger.Kind.RESTORED);
        int redone = 0;
        int failed = 0;
        for (var entry : last.values()) {
            try {
                if (transaction.get(() -> purges.redo(entry.memberId(), entry.at(), entry.kind() == MemberLedger.Kind.PURGED))) {
                    redone++;
                }
            } catch (RuntimeException e) {
                failed++;
                log.warn("Doing member {} again from the ledger failed: {}", entry.memberId(), e.getClass().getName());
            }
        }
        return new Result(last.size(), redone, failed, lines.unreadable());
    }

    /**
     * The ledger's lines about members the database has. A restored database gives the numbers of those who joined
     * after the backup out again, so a line from before the member joined is about someone else and is passed over
     * (the ledger keeps whole seconds).
     */
    private List<MemberLedger.Entry> linesOfMembersHere(List<MemberLedger.Entry> entries) {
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
        // A file that cannot be read or written fails the job, which tells administrators.
        tellUnreadable(ledger.prune().unreadable());
    }
}
