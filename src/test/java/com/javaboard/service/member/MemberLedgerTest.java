package com.javaboard.service.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Withdrawals and purges noted outside the database and done again when a restored database lost them (design review
 * 04 S11). The server's ledger notes every member; replaying copies only this class's lines into a ledger of its own,
 * so members of other test classes sharing the context are left alone.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MemberLedgerTest extends WebIntegrationTest {

    @Autowired
    private MemberLedger serverLedger;

    @Autowired
    private UserRepository users;

    @Autowired
    private MemberPurgeService purges;

    @Autowired
    private MemberAutoPurge autoPurge;

    @Autowired
    private NewTransaction transaction;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private Path file;
    private MemberLedger ledger;
    private MemberLedgerReplay replay;

    @BeforeAll
    void ownLedger() throws Exception {
        file = Files.createTempFile("javaboard-ledger-test", ".tsv");
        Files.delete(file);
        ledger = new MemberLedger(file, 30);
        replay = new MemberLedgerReplay(ledger, purges, autoPurge, transaction);
    }

    private long member(String username) {
        return users.save(new User(username, "{noop}unused")).getId();
    }

    private void withdraw(long id, Instant at) {
        transactionTemplate.executeWithoutResult(status -> {
            var user = users.findById(id).orElseThrow();
            user.setStatus(MemberStatus.WITHDRAWN);
            user.setWithdrawnAt(at);
        });
    }

    /** What the server noted about the member, copied into this class's ledger. */
    private void copy(long id) {
        serverLedger.entries().stream().filter(entry -> entry.memberId() == id).forEach(ledger::append);
    }

    private User reload(long id) {
        return users.findById(id).orElseThrow();
    }

    @Test
    void aWithdrawalLostByARestoreIsDoneAgainWithItsTime() {
        long id = member("ledger-gone");
        var at = Instant.now().minus(Duration.ofDays(2)).truncatedTo(ChronoUnit.SECONDS);
        withdraw(id, at);
        copy(id);
        assertThat(ledger.entries()).contains(new MemberLedger.Entry(at, id, MemberLedger.Kind.WITHDRAWN));

        // A database restored from before the withdrawal.
        jdbcTemplate.update("UPDATE users SET status = 'ACTIVE', withdrawn_at = NULL WHERE id = ?", id);
        assertThat(replay.replay()).isEqualTo(1);
        assertThat(reload(id).getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(reload(id).getWithdrawnAt()).isEqualTo(at);
        assertThat(replay.replay()).as("nothing left to do").isZero();
    }

    @Test
    void aPurgeLostByARestoreIsDoneAgain() {
        long id = member("ledger-purged");
        withdraw(id, Instant.now().minus(Duration.ofDays(40)));
        transactionTemplate.executeWithoutResult(status -> purges.purgeWithdrawnBefore(id, Instant.now()));
        assertThat(reload(id).getPurgedAt()).isNotNull();
        copy(id);
        assertThat(ledger.entries()).extracting(MemberLedger.Entry::memberId, MemberLedger.Entry::kind)
                .contains(org.assertj.core.groups.Tuple.tuple(id, MemberLedger.Kind.PURGED));

        jdbcTemplate.update("UPDATE users SET status = 'ACTIVE', withdrawn_at = NULL, purged_at = NULL, "
                + "username = 'ledger-purged' WHERE id = ?", id);
        assertThat(replay.replay()).isEqualTo(1);
        var user = reload(id);
        assertThat(user.getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(user.getPurgedAt()).isNotNull();
        assertThat(user.getUsername()).isNotEqualTo("ledger-purged");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM admin_audit_logs WHERE target_id = ? "
                + "AND detail LIKE '%restored=true%'", Integer.class, String.valueOf(id))).isEqualTo(2);
    }

    @Test
    void aRestoredMemberIsNotWithdrawnAgainOnStartUp() {
        long id = member("ledger-restored");
        withdraw(id, Instant.now().minus(Duration.ofDays(1)));
        transactionTemplate.executeWithoutResult(status -> {
            var user = users.findById(id).orElseThrow();
            user.setStatus(MemberStatus.ACTIVE);
            user.setWithdrawnAt(null);
        });
        copy(id);
        assertThat(ledger.entries()).filteredOn(entry -> entry.memberId() == id)
                .extracting(MemberLedger.Entry::kind).containsExactly(MemberLedger.Kind.WITHDRAWN, MemberLedger.Kind.RESTORED);

        assertThat(replay.replay()).isZero();
        assertThat(reload(id).getStatus()).isEqualTo(MemberStatus.ACTIVE);

        // Withdrawn again after the restore: that counts.
        withdraw(id, Instant.now().truncatedTo(ChronoUnit.SECONDS));
        ledger.append(serverLedger.entries().stream().filter(entry -> entry.memberId() == id).toList().getLast());
        jdbcTemplate.update("UPDATE users SET status = 'ACTIVE', withdrawn_at = NULL WHERE id = ?", id);
        assertThat(replay.replay()).isEqualTo(1);
        assertThat(reload(id).getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
    }

    @Test
    void linesOlderThanTheBackupsAreDropped() throws Exception {
        ledger.append(new MemberLedger.Entry(Instant.now().minus(Duration.ofDays(31)), 999_999, MemberLedger.Kind.PURGED));
        assertThat(ledger.entries()).extracting(MemberLedger.Entry::memberId).doesNotContain(999_999L);
        ledger.prune();
        assertThat(Files.readString(file)).doesNotContain("999999");
        // Only the member's number, which and when.
        assertThat(Files.readAllLines(file)).allMatch(line -> line.matches("\\d+\t\\d+\t(WITHDRAWN|PURGED|RESTORED)"));
    }
}
