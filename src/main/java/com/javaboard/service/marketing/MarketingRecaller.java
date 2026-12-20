package com.javaboard.service.marketing;

import com.javaboard.repository.marketing.MarketingCampaignRepository;
import com.javaboard.service.system.JobLabel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;

/**
 * Takes back what marketing mailings sent once an administrator asked for it (회수), from the queue and never during
 * the request: a scheduled task ({@code javaboard.marketing.interval}, 1 minute) claims each mailing asked back (one
 * server at a time, like {@link MarketingWorker}) and lets its way's sender remove {@value #BATCH} at a time, each batch
 * in a transaction of its own with the count, until nothing is left. A notice whose period ended
 * ({@code expires_at}) is asked back here first, the same way (one not sent yet is canceled).
 */
@Component
public class MarketingRecaller {

    private static final int BATCH = 500;

    private final MarketingCampaignRepository campaigns;
    private final MarketingSenders senders;
    private final TransactionTemplate transaction;
    private final boolean scheduled;

    /** {@code javaboard.marketing.scheduled=false} leaves it to {@link #work()} calls (tests). */
    public MarketingRecaller(MarketingCampaignRepository campaigns, MarketingSenders senders,
                             PlatformTransactionManager transactions,
                             @Value("${javaboard.marketing.scheduled:true}") boolean scheduled) {
        this.campaigns = campaigns;
        this.senders = senders;
        this.transaction = new TransactionTemplate(transactions);
        this.scheduled = scheduled;
    }

    @JobLabel("마케팅 발송 회수")
    @Scheduled(fixedDelayString = "${javaboard.marketing.interval:1m}")
    public void scheduledWork() {
        if (scheduled) {
            work();
        }
    }

    /** Asks back the notices whose period ended, then takes back every mailing asked back. */
    public void work() {
        var now = Instant.now();
        transaction.executeWithoutResult(status -> {
            campaigns.cancelExpired(now);
            campaigns.expire(now);
        });
        for (var id : campaigns.findRecallDue(Instant.now().minus(MarketingWorker.CLAIM_FOR), Limit.of(10))) {
            Integer claimed = transaction.execute(status ->
                    campaigns.claimRecall(id, Instant.now(), Instant.now().minus(MarketingWorker.CLAIM_FOR)));
            if (claimed != null && claimed > 0) {
                recall(id);
            }
        }
    }

    private void recall(Long id) {
        var campaign = campaigns.findById(id).orElse(null);
        if (campaign == null) {
            return;
        }
        var sender = senders.of(campaign.getChannel()).filter(MarketingSender::recallable);
        var recall = new MarketingRecall(id, campaign.getSenderId(), campaign.isNotice());
        while (sender.isPresent()) {
            Integer taken = transaction.execute(status -> {
                int count = sender.get().recall(recall, BATCH);
                if (count > 0) {
                    campaigns.recalled(id, count, Instant.now());
                }
                return count;
            });
            if (taken == null || taken == 0) {
                break;
            }
        }
        transaction.executeWithoutResult(status -> campaigns.finishRecall(id, Instant.now()));
    }
}
