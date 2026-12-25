package com.javaboard.controller.message;

import com.javaboard.service.message.MessageMemberCleaner;
import com.javaboard.service.message.MessageRetention;
import com.javaboard.support.InParallel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A message's photos and their files go with the last message that has them: removed by both sides, past the retention
 * period, or of a purged member. Usernames start with "mpc-".
 */
class MessagePhotoCleanupTest extends MessagePhotoWebTest {

    @Autowired
    private com.javaboard.service.message.MessageService messages;

    @Autowired
    private MessageRetention retention;

    @Autowired
    private MessageMemberCleaner cleaner;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @BeforeAll
    void seed() {
        members(Map.of("mpc-from", "사진청소보낸이", "mpc-to", "사진청소받은이", "mpc-too", "사진청소같이", "mpc-gone", "사진청소떠난이"));
    }

    private long user(String username) {
        return Long.parseLong(userId(username));
    }

    private String file(long group) {
        var name = photos.findByGroupIdOrderById(group).getFirst().getStoredName();
        assertThat(store.find(name)).isPresent();
        return name;
    }

    private void expectGone(long group, String file) {
        assertThat(photos.findByGroupIdOrderById(group)).isEmpty();
        assertThat(store.find(file)).as("the file on disk").isEmpty();
    }

    @Test
    void theyStayUntilTheLastCopyIsRemovedByBothSides() throws Exception {
        sent(member("mpc-from"), List.of("사진청소받은이", "사진청소같이"), "나눠 가진 사진", photo("하나.png"));
        long first = messageTo("mpc-to", "나눠 가진 사진");
        long second = messageTo("mpc-too", "나눠 가진 사진");
        long group = group(first);
        var file = file(group);

        messages.remove(user("mpc-to"), List.of(first));
        messages.remove(user("mpc-from"), List.of(first, second));
        assertThat(get(member("mpc-too"), photoAddress(second)).statusCode()).as("the other receiver").isEqualTo(200);
        messages.remove(user("mpc-too"), List.of(second));
        expectGone(group, file);
    }

    /** The last two copies removed at the same moment: one of the two sees that no message is left. */
    @Test
    void theLastTwoCopiesRemovedInParallelLeaveNoPhoto() throws Exception {
        var from = member("mpc-from");
        for (int round = 0; round < 5; round++) {
            var title = "함께 지우기 " + round;
            sent(from, List.of("사진청소받은이", "사진청소같이"), title, photo("하나.png"));
            long first = messageTo("mpc-to", title);
            long second = messageTo("mpc-too", title);
            long group = group(first);
            var file = file(group);
            messages.remove(user("mpc-from"), List.of(first, second));
            long to = user("mpc-to");
            long too = user("mpc-too");
            InParallel.run(2, n -> n == 0 ? messages.remove(to, List.of(first)) : messages.remove(too, List.of(second)));
            expectGone(group, file);
        }
    }

    @Test
    void theyGoWithAMessagePastTheRetentionPeriod() throws Exception {
        sent(member("mpc-from"), List.of("사진청소받은이"), "오래된 사진 쪽지", photo("옛.png"));
        long message = messageTo("mpc-to", "오래된 사진 쪽지");
        long group = group(message);
        var file = file(group);
        jdbcTemplate.update("UPDATE messages SET created_at = ? WHERE id = ?",
                Timestamp.from(Instant.parse("2020-01-01T00:00:00Z")), message);
        retention.removeBefore(Instant.parse("2021-01-01T00:00:00Z"));
        expectGone(group, file);
    }

    @Test
    void theyGoWithAPurgedReceiverButNotWithAPurgedSender() throws Exception {
        sent(member("mpc-gone"), List.of("사진청소받은이"), "떠난이가 보낸 사진", photo("보낸.png"));
        sent(member("mpc-from"), List.of("사진청소떠난이"), "떠난이가 받은 사진", photo("받은.png"));
        long left = messageTo("mpc-to", "떠난이가 보낸 사진");
        long group = group(messageTo("mpc-gone", "떠난이가 받은 사진"));
        var file = file(group);
        transactionTemplate.executeWithoutResult(status -> cleaner.clean(user("mpc-gone")));
        expectGone(group, file);
        assertThat(get(member("mpc-to"), photoAddress(left)).statusCode()).as("the receiver keeps it").isEqualTo(200);
    }
}
