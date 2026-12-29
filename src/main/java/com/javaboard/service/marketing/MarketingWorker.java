package com.javaboard.service.marketing;

import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.marketing.MarketingCampaign;
import com.javaboard.domain.marketing.MarketingFailure;
import com.javaboard.domain.marketing.MarketingStatus;
import com.javaboard.repository.marketing.MarketingCampaignRepository;
import com.javaboard.repository.marketing.MarketingFailureRepository;
import com.javaboard.service.member.MarketingRecipients;
import com.javaboard.service.member.MemberAudience;
import com.javaboard.service.restriction.SiteRestrictions;
import com.javaboard.service.system.JobLabel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Sends marketing mailings from the queue they are kept in ({@code marketing_campaigns}), never during the request
 * that saved them: a scheduled task ({@code javaboard.marketing.interval}, 1 minute) takes each mailing whose time has
 * come and goes through the members who receive marketing by its way ({@link MarketingRecipients}, ACTIVE members who
 * agreed and chose that way) in id order, narrowed to its audience ({@link MemberAudience}). Each member is sent in a
 * transaction of their own together with the mailing's progress, so a stopped server carries on after the last member
 * done (another server takes a mailing whose claim is older than {@link #CLAIM_FOR}) and nobody gets it twice. A
 * member the sender cannot reach is kept as a failure with its reason; the others are only counted. An administrator's
 * 중지 ({@link MarketingCampaignRepository#stop}) ends the sending at the next member: their progress update finds the
 * mailing no longer SENDING and what was just sent to them is rolled back. A notice (공지) goes to every ACTIVE member
 * of its audience ({@link MemberAudience#activeMemberIds}) whatever they chose, without the common footer, and does not
 * need the marketing consent switched on.
 */
@Component
public class MarketingWorker {

    static final Duration CLAIM_FOR = Duration.ofMinutes(10);
    private static final int BATCH = 500;
    private static final Logger log = LoggerFactory.getLogger(MarketingWorker.class);

    private final MarketingCampaignRepository campaigns;
    private final MarketingFailureRepository failures;
    private final MarketingRecipients recipients;
    private final MemberAudience audiences;
    private final MarketingSenders senders;
    private final MarketingFooter footer;
    private final TransactionTemplate transaction;
    private final boolean scheduled;
    private final SiteRestrictions restrictions;

    /** {@code javaboard.marketing.scheduled=false} leaves sending to {@link #work()} calls (tests). */
    public MarketingWorker(MarketingCampaignRepository campaigns, MarketingFailureRepository failures,
                           MarketingRecipients recipients, MemberAudience audiences, MarketingSenders senders,
                           MarketingFooter footer, TransactionTemplate transaction, SiteRestrictions restrictions,
                           @org.springframework.beans.factory.annotation.Value("${javaboard.marketing.scheduled:true}") boolean scheduled) {
        this.scheduled = scheduled;
        this.restrictions = restrictions;
        this.campaigns = campaigns;
        this.failures = failures;
        this.recipients = recipients;
        this.audiences = audiences;
        this.senders = senders;
        this.footer = footer;
        this.transaction = transaction;
    }

    @JobLabel("마케팅·공지 발송")
    @Scheduled(fixedDelayString = "${javaboard.marketing.interval:1m}")
    public void scheduledWork() {
        if (scheduled) {
            work();
        }
    }

    /** Sends every mailing whose time has come; while the site is read-only they wait. */
    public void work() {
        if (restrictions.readOnly()) {
            return;
        }
        var now = Instant.now();
        for (var id : campaigns.findDue(now, now.minus(CLAIM_FOR), Limit.of(10))) {
            Integer claimed = transaction.execute(status -> campaigns.claim(id, Instant.now(), Instant.now().minus(CLAIM_FOR)));
            if (claimed != null && claimed > 0) {
                send(id);
            }
        }
    }

    private void send(Long id) {
        var campaign = campaigns.findById(id).orElse(null);
        if (campaign == null) {
            return;
        }
        var sender = senders.of(campaign.getChannel());
        if (sender.isEmpty() || (!campaign.isNotice() && !senders.consentAsked())) {
            finish(id, MarketingStatus.STOPPED);
            return;
        }
        var text = campaign.isNotice() ? campaign.getContent() : MarketingFooter.join(campaign.getContent(), footer.text());
        long after = campaign.getLastUserId();
        while (true) {
            var ids = campaign.isNotice() ? audiences.activeMemberIds(after, BATCH)
                    : recipients.activeMemberIds(campaign.getChannel(), after, BATCH);
            if (ids.isEmpty()) {
                finish(id, MarketingStatus.DONE);
                return;
            }
            var wanted = audience(campaign, ids);
            for (var userId : ids) {
                if (wanted.contains(userId) && !sendOne(campaign, sender.get(), userId, text)) {
                    return;
                }
            }
            after = ids.getLast();
            long last = after;
            Integer moved = transaction.execute(status -> campaigns.advance(id, last, 0, 0, Instant.now()));
            if (moved == null || moved == 0) {
                return;
            }
        }
    }

    private Set<Long> audience(MarketingCampaign campaign, List<Long> ids) {
        if (campaign.getAudience() == MarketingAudience.LEVEL && campaign.getMinLevel() != null) {
            return audiences.atLevel(ids, campaign.getMinLevel());
        }
        if (campaign.getAudience() == MarketingAudience.GROUP) {
            return campaign.getGroupId() == null ? Set.of() : audiences.inGroup(ids, campaign.getGroupId());
        }
        return Set.copyOf(ids);
    }

    /** Sends to one member; false once an administrator stopped the mailing (nothing is sent or kept for them). */
    private boolean sendOne(MarketingCampaign campaign, MarketingSender sender, Long userId, String text) {
        var delivery = new MarketingDelivery(campaign.getId(), userId, campaign.getSenderId(), campaign.getTitle(), text,
                MarketingLinks.page(campaign, userId), campaign.isNotice());
        String reason;
        try {
            transaction.executeWithoutResult(status -> {
                sender.send(delivery);
                moveOn(campaign.getId(), userId, 1, 0);
            });
            return true;
        } catch (Stopped stopped) {
            return false;
        } catch (MarketingRefusal refused) {
            reason = refused.getMessage();
        } catch (RuntimeException e) {
            log.warn("Marketing mailing {} could not reach a member: {}", campaign.getId(), e.getClass().getSimpleName());
            reason = "오류: " + e.getClass().getSimpleName();
        }
        String why = reason;
        try {
            transaction.executeWithoutResult(status -> {
                failures.save(new MarketingFailure(campaign.getId(), userId, why));
                moveOn(campaign.getId(), userId, 0, 1);
            });
            return true;
        } catch (Stopped stopped) {
            return false;
        }
    }

    /** Counts the member in the mailing's progress; throws {@link Stopped} (rolling back their send) once it is stopped. */
    private void moveOn(Long id, Long userId, int sent, int failed) {
        if (campaigns.advance(id, userId, sent, failed, Instant.now()) == 0) {
            throw new Stopped();
        }
    }

    /** The mailing was stopped (중지) while it was being sent. */
    private static final class Stopped extends RuntimeException {
        Stopped() {
            super(null, null, false, false);
        }
    }

    private void finish(Long id, MarketingStatus status) {
        transaction.executeWithoutResult(tx -> campaigns.finish(id, status, Instant.now()));
    }
}
