package com.javaboard.service.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
    private UserProfileRepository profiles;

    @Autowired
    private MemberAutoPurge autoPurge;

    @Autowired
    private NewTransaction transaction;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private final AdminAlerts alerts = mock(AdminAlerts.class);
    private Path file;
    private MemberLedger ledger;
    private MemberLedgerReplay replay;

    @BeforeAll
    void ownLedger() throws Exception {
        file = Files.createTempFile("javaboard-ledger-test", ".tsv");
        Files.delete(file);
        ledger = new MemberLedger(file, 30, alerts);
        replay = new MemberLedgerReplay(ledger, purges, autoPurge, transaction, users, alerts);
    }

    private long member(String username) {
        return member(username, Instant.now().minus(Duration.ofDays(100)));
    }

    private long member(String username, Instant joined) {
        long id = users.save(new User(username, "{noop}unused")).getId();
        jdbcTemplate.update("UPDATE users SET created_at = ? WHERE id = ?", java.sql.Timestamp.from(joined), id);
        return id;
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
        assertThat(replay.replay().redone()).isEqualTo(1);
        assertThat(reload(id).getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(reload(id).getWithdrawnAt()).isEqualTo(at);
        assertThat(replay.replay().redone()).as("nothing left to do").isZero();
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
        assertThat(replay.replay().redone()).isEqualTo(1);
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

        assertThat(replay.replay().redone()).isZero();
        assertThat(reload(id).getStatus()).isEqualTo(MemberStatus.ACTIVE);

        // Withdrawn again after the restore: that counts.
        withdraw(id, Instant.now().truncatedTo(ChronoUnit.SECONDS));
        ledger.append(serverLedger.entries().stream().filter(entry -> entry.memberId() == id).toList().getLast());
        jdbcTemplate.update("UPDATE users SET status = 'ACTIVE', withdrawn_at = NULL WHERE id = ?", id);
        assertThat(replay.replay().redone()).isEqualTo(1);
        assertThat(reload(id).getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
    }

    /** The database was restored, and a new member got the number of one who joined and left after the backup. */
    @Test
    void aNewMemberWithTheNumberOfOneWhoLeftIsNotTouched() {
        var now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        long afterWithdrawal = member("ledger-new-a", now.minus(Duration.ofHours(1)));
        long afterPurge = member("ledger-new-b", now.minus(Duration.ofHours(1)));
        ledger.append(new MemberLedger.Entry(now.minus(Duration.ofDays(2)), afterWithdrawal, MemberLedger.Kind.WITHDRAWN));
        ledger.append(new MemberLedger.Entry(now.minus(Duration.ofDays(2)), afterPurge, MemberLedger.Kind.PURGED));

        assertThat(replay.replay().redone()).isZero();
        assertThat(reload(afterWithdrawal).getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(reload(afterPurge).getPurgedAt()).isNull();

        // The new member's own withdrawal, lost by another restore, counts although the number was purged before.
        ledger.append(new MemberLedger.Entry(now.minus(Duration.ofMinutes(5)), afterPurge, MemberLedger.Kind.WITHDRAWN));
        assertThat(replay.replay().redone()).isEqualTo(1);
        assertThat(reload(afterPurge).getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        assertThat(reload(afterPurge).getPurgedAt()).isNull();
    }

    /** A member who joined and withdrew within one second (the ledger keeps whole seconds). */
    @Test
    void aWithdrawalInTheSecondOfTheSignUpCounts() {
        var second = Instant.now().minus(Duration.ofDays(1)).truncatedTo(ChronoUnit.SECONDS);
        long id = member("ledger-quick", second.plusMillis(700));
        ledger.append(new MemberLedger.Entry(second, id, MemberLedger.Kind.WITHDRAWN));
        assertThat(replay.replay().redone()).isEqualTo(1);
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

    /** Restored from before the cancel, a sign-up never finished gives its nickname up again; a member who was one keeps it. */
    @Test
    void aCancelledSignUpLosesItsNicknameAgainAndAPurgedMemberDoesNot() {
        members().members("Ledger!pass123", Map.of("ledger-unfinished", "안끝난가입", "ledger-member", "남는닉네임"));
        long unfinished = members().id("ledger-unfinished");
        long purged = members().id("ledger-member");
        var joined = java.sql.Timestamp.from(Instant.now().minus(Duration.ofDays(100)));
        for (long id : new long[]{unfinished, purged}) {
            jdbcTemplate.update("UPDATE users SET created_at = ?, member_level = 1, signup_pending = ? WHERE id = ?", joined, id == unfinished, id);
            jdbcTemplate.update("UPDATE user_profiles SET email = ?, email_verified = FALSE, email_verified_at = NULL WHERE user_id = ?",
                    "ledger-" + id + "@example.test", id);
        }
        assertThat(purges.cancelUnverified(unfinished, Instant.now())).isTrue();
        withdraw(purged, Instant.now().minus(Duration.ofDays(40)));
        assertThat(purges.purgeWithdrawnBefore(purged, Instant.now())).isTrue();
        assertThat(nickname(unfinished)).isEqualTo(reload(unfinished).getUsername());
        assertThat(nickname(purged)).isEqualTo("남는닉네임");
        copy(unfinished);
        copy(purged);

        restore(unfinished, "ledger-unfinished", "안끝난가입");
        restore(purged, "ledger-member", "남는닉네임");
        assertThat(replay.replay().redone()).isEqualTo(2);
        assertThat(nickname(unfinished)).as("free for others again").isEqualTo(reload(unfinished).getUsername())
                .startsWith("삭제된 회원");
        assertThat(nickname(purged)).as("on their posts").isEqualTo("남는닉네임");
        for (long id : new long[]{unfinished, purged}) {
            assertThat(reload(id).getPurgedAt()).isNotNull();
            assertThat(jdbcTemplate.queryForObject("SELECT email FROM user_profiles WHERE user_id = ?", String.class, id)).isNull();
        }
        var alias = nickname(unfinished);
        assertThat(replay.replay().redone()).as("nothing left to do").isZero();
        assertThat(nickname(unfinished)).isEqualTo(alias);
    }

    private String nickname(long id) {
        return jdbcTemplate.queryForObject("SELECT nickname FROM user_profiles WHERE user_id = ?", String.class, id);
    }

    /** The member as a backup from before has them. */
    private void restore(long id, String username, String nickname) {
        jdbcTemplate.update("UPDATE users SET username = ?, status = 'ACTIVE', withdrawn_at = NULL, purged_at = NULL, signup_pending = ? WHERE id = ?",
                username, username.endsWith("unfinished"), id);
        transactionTemplate.executeWithoutResult(status -> {
            var profile = profiles.findById(id).orElseThrow();
            profile.setNickname(nickname);
            profile.setEmail("ledger-" + id + "@example.test");
        });
    }

    /** A line spoiled on the disk costs itself only, now and at the daily cleaning, and administrators hear of it. */
    @Test
    void aBrokenLineLeavesTheOthers(@TempDir Path folder) throws Exception {
        var broken = folder.resolve("ledger.tsv");
        var kept = new MemberLedger.Entry(Instant.now().truncatedTo(ChronoUnit.SECONDS), 999_998, MemberLedger.Kind.PURGED);
        Files.writeString(broken, kept.line() + "\n");
        Files.write(broken, new byte[]{(byte) 0xff, 0, '\n'}, StandardOpenOption.APPEND);
        var told = mock(AdminAlerts.class);
        var own = new MemberLedger(broken, 30, told);
        var ownReplay = new MemberLedgerReplay(own, purges, autoPurge, transaction, users, told);

        assertThat(own.entries()).containsExactly(kept);
        assertThat(ownReplay.replay()).isEqualTo(new MemberLedgerReplay.Result(0, 0, 0, 1));
        ownReplay.prune();
        assertThat(Files.readAllLines(broken)).containsExactly(kept.line());
        verify(told).raise(eq(MemberLedger.ALERT_KIND), eq("lines"), anyString(), contains("1줄"));
        assertThat(folder).isDirectoryContaining(path -> path.equals(broken)).isDirectoryNotContaining(path -> !path.equals(broken));
    }

    /** A ledger that cannot be read is neither taken for an empty one nor emptied. */
    @Test
    void aLedgerThatCannotBeReadIsToldAndLeftAlone(@TempDir Path folder) throws Exception {
        // A folder in the file's place: reading and writing fail, also for root.
        var unreadable = Files.createDirectory(folder.resolve("ledger.tsv"));
        var told = mock(AdminAlerts.class);
        var own = new MemberLedger(unreadable, 30, told);
        var ownReplay = new MemberLedgerReplay(own, purges, mock(MemberAutoPurge.class), transaction, users, told);

        ownReplay.onStart();
        verify(told).raise(eq(MemberLedger.ALERT_KIND), eq("read"), anyString(), anyString());
        assertThatThrownBy(ownReplay::prune).as("the job fails, which is told").isInstanceOf(UncheckedIOException.class);
        assertThat(unreadable).isDirectory();

        own.append(new MemberLedger.Entry(Instant.now(), 999_997, MemberLedger.Kind.WITHDRAWN));
        verify(told).raise(eq(MemberLedger.ALERT_KIND), eq("write"), anyString(), argThat(
                message -> !message.contains("999997")));
    }

    /** One member that fails does not stop the next; administrators are told how many, and the next start tries again. */
    @Test
    void aMemberThatFailsIsCountedAndTriedAgain(@TempDir Path folder) {
        long failing = member("ledger-fails");
        long fine = member("ledger-fine");
        var at = Instant.now().minus(Duration.ofDays(1)).truncatedTo(ChronoUnit.SECONDS);
        var told = mock(AdminAlerts.class);
        var own = new MemberLedger(folder.resolve("ledger.tsv"), 30, told);
        own.append(new MemberLedger.Entry(at, failing, MemberLedger.Kind.WITHDRAWN));
        own.append(new MemberLedger.Entry(at, fine, MemberLedger.Kind.WITHDRAWN));
        var halfBroken = mock(MemberPurgeService.class);
        when(halfBroken.redo(anyLong(), any(), anyBoolean())).thenAnswer(call -> {
            if (call.getArgument(0, Long.class) == failing) {
                throw new IllegalStateException("test");
            }
            return purges.redo(call.getArgument(0), call.getArgument(1), call.getArgument(2));
        });

        new MemberLedgerReplay(own, halfBroken, mock(MemberAutoPurge.class), transaction, users, told).onStart();
        verify(told).raise(eq(MemberLedger.ALERT_KIND), eq("redo"), anyString(), contains("1명"));
        assertThat(reload(failing).getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(reload(fine).getStatus()).isEqualTo(MemberStatus.WITHDRAWN);

        var next = mock(AdminAlerts.class);
        var again = new MemberLedgerReplay(own, purges, mock(MemberAutoPurge.class), transaction, users, next);
        assertThat(again.replay()).isEqualTo(new MemberLedgerReplay.Result(2, 1, 0, 0));
        assertThat(reload(failing).getStatus()).isEqualTo(MemberStatus.WITHDRAWN);
        verify(next, never()).raise(anyString(), anyString(), anyString(), anyString());
    }
}
