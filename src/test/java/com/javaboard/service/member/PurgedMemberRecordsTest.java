package com.javaboard.service.member;

import com.javaboard.domain.maillog.MailRequest;
import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.marketing.MarketingCampaign;
import com.javaboard.domain.marketing.MarketingFailure;
import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.domain.ratelimit.RateLimitLog;
import com.javaboard.domain.report.BoardReport;
import com.javaboard.support.WebIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Records that keep a member's number without a reference to the member: after the purge they no longer say whose they
 * were, while what an abuse check needs (address, time) and other members' records stay.
 */
class PurgedMemberRecordsTest extends WebIntegrationTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private MemberPurgeService purges;

    @Autowired
    private TransactionTemplate transaction;

    private record Records(MailRequest mail, RateLimitLog limit, MarketingFailure failure, BoardReport marked) {
    }

    private long withdrawn(String username) {
        return transaction.execute(status -> {
            var user = new User(username, "{noop}unused");
            user.setStatus(MemberStatus.WITHDRAWN);
            user.setWithdrawnAt(Instant.now().minus(Duration.ofDays(40)));
            entityManager.persist(user);
            return user.getId();
        });
    }

    private Records recordsOf(long id, long campaign) {
        return transaction.execute(status -> {
            var mail = new MailRequest(MailRequestKind.PASSWORD_RESET, MailRequestResult.SENT, id, "0".repeat(64), "203.0.113.71");
            var limit = new RateLimitLog(RateLimitArea.values()[0], "203.0.113.71", id, Duration.ZERO, null, null, null, null);
            var failure = new MarketingFailure(campaign, id, "test");
            // Marked false by the member while they were an administrator too.
            var marked = BoardReport.ofMessage(1L, null, "purged-records", "test", null, "SPAM", null);
            marked.markFalse(id, Instant.now());
            List.of(mail, limit, failure, marked).forEach(entityManager::persist);
            return new Records(mail, limit, failure, marked);
        });
    }

    @Test
    void theRecordsForgetThePurgedMemberOnly() {
        long gone = withdrawn("purged-records-a");
        long other = withdrawn("purged-records-b");
        long campaign = transaction.execute(status -> {
            var mailing = new MarketingCampaign(MarketingChannel.MESSAGE, MarketingAudience.ALL, null, null, null,
                    "purged-records", "test", "{}", Instant.now().plus(Duration.ofDays(300)), "purged-records");
            entityManager.persist(mailing);
            return mailing.getId();
        });
        try {
            var records = recordsOf(gone, campaign);
            var others = recordsOf(other, campaign);

            assertThat(purges.purgeWithdrawnBefore(gone, Instant.now())).isTrue();

            var mail = entityManager.find(MailRequest.class, records.mail().getId());
            assertThat(mail.getUserId()).isNull();
            assertThat(mail.getIpAddress()).as("still counted by address").isEqualTo("203.0.113.71");
            var limit = entityManager.find(RateLimitLog.class, records.limit().getId());
            assertThat(limit.getUserId()).isNull();
            assertThat(limit.getIpAddress()).isEqualTo("203.0.113.71");
            assertThat(entityManager.find(MarketingFailure.class, records.failure().getId())).isNull();
            assertThat(falseBy(records)).isNull();

            assertThat(entityManager.find(MailRequest.class, others.mail().getId()).getUserId()).isEqualTo(other);
            assertThat(entityManager.find(RateLimitLog.class, others.limit().getId()).getUserId()).isEqualTo(other);
            assertThat(entityManager.find(MarketingFailure.class, others.failure().getId())).isNotNull();
            assertThat(falseBy(others)).isEqualTo(other);
        } finally {
            transaction.executeWithoutResult(status -> {
                entityManager.createQuery("delete from MarketingFailure f where f.campaignId = :id").setParameter("id", campaign).executeUpdate();
                entityManager.createQuery("delete from MarketingCampaign c where c.id = :id").setParameter("id", campaign).executeUpdate();
                entityManager.createQuery("delete from BoardReport r where r.targetSummary like 'purged-records%'").executeUpdate();
            });
        }
    }

    private Long falseBy(Records records) {
        return jdbcTemplate.queryForObject("select false_by from board_reports where id = ?", Long.class, records.marked().getId());
    }
}
