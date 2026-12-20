package com.javaboard.service.member;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.mcp.McpUsageCounter;
import com.javaboard.service.notification.NotificationService;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Nothing new is written for a member who withdrew or was purged (개인정보: 탈퇴·삭제 회원 모두 막기): their posts stay,
 * so comments, votes or a chosen answer would otherwise add notifications and points the purge already deleted (or
 * will find again). A blocked member still gets them.
 */
class WithdrawnMemberWritesTest extends WebIntegrationTest {

    @Autowired
    private UserRepository users;

    @Autowired
    private NotificationService notifications;

    @Autowired
    private PointLedger ledger;

    @Autowired
    private McpUsageCounter mcpUsage;

    @Autowired
    private MemberPurgeService purges;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private long member(String username, MemberStatus status) {
        var id = users.save(new User(username, "{noop}unused")).getId();
        transactionTemplate.executeWithoutResult(tx -> {
            var user = users.findById(id).orElseThrow();
            user.setStatus(status);
            if (status == MemberStatus.WITHDRAWN) {
                user.setWithdrawnAt(Instant.now().minus(Duration.ofDays(40)));
            }
        });
        return id;
    }

    private void touch(long id, String refId) {
        transactionTemplate.executeWithoutResult(tx -> {
            notifications.notify(id, NotificationType.COMMENT, null, 1L, "/boards/free/1", "댓글");
            ledger.apply(PointChange.once(id, 10, PointReason.RECOMMENDED, refId, null));
            ledger.applyAll(List.of(new PointChange(id, com.javaboard.domain.point.PointEntryType.EARN, 5,
                    PointReason.RECOMMENDED, refId + "-all", null, "추천", false, false)));
        });
        mcpUsage.count(id, null, null);
        mcpUsage.flush();
    }

    private int rows(String table, long id) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE user_id = ?", Integer.class, id);
    }

    @Test
    void withdrawnAndPurgedMembersGetNoNotificationsPointsOrUsage() {
        long withdrawn = member("writes-withdrawn", MemberStatus.WITHDRAWN);
        long purged = member("writes-purged", MemberStatus.WITHDRAWN);
        assertThat(purges.purgeWithdrawnBefore(purged, Instant.now())).isTrue();
        long blocked = member("writes-blocked", MemberStatus.BLOCKED);
        long active = member("writes-active", MemberStatus.ACTIVE);

        for (long id : List.of(withdrawn, purged, blocked, active)) {
            touch(id, "writes-" + id);
        }

        for (long id : List.of(withdrawn, purged)) {
            assertThat(rows("notifications", id)).as("notifications of %d", id).isZero();
            assertThat(rows("point_histories", id)).as("points of %d", id).isZero();
            assertThat(rows("mcp_usage", id)).as("AI usage of %d", id).isZero();
            assertThat(users.findById(id).orElseThrow().getPoints()).isEqualTo(0L);
        }
        for (long id : List.of(blocked, active)) {
            assertThat(rows("notifications", id)).isEqualTo(1);
            assertThat(rows("point_histories", id)).isEqualTo(2);
            assertThat(rows("mcp_usage", id)).isEqualTo(1);
        }
    }
}
