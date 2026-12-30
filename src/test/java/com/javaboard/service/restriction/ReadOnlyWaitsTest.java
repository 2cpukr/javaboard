package com.javaboard.service.restriction;

import com.javaboard.repository.giveaway.GiveawayRepository;
import com.javaboard.repository.marketing.MarketingCampaignRepository;
import com.javaboard.service.giveaway.GiveawayDraw;
import com.javaboard.service.marketing.MarketingWorker;
import com.javaboard.service.point.PointExpiry;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** What the site does by itself with members' points, giveaways and mailings waits while it is read-only and goes on after. */
class ReadOnlyWaitsTest {

    private final SiteRestrictions restrictions = mock(SiteRestrictions.class);

    /** Runs {@code job} read-only, when it must not look at {@code read}, and once more after. */
    private void waits(Runnable job, Object read) {
        when(restrictions.readOnly()).thenReturn(true);
        job.run();
        verifyNoInteractions(read);
        when(restrictions.readOnly()).thenReturn(false);
        job.run();
        assertThat(mockingDetails(read).getInvocations()).isNotEmpty();
    }

    @Test
    void pointsDoNotExpire() {
        var transactions = mock(TransactionTemplate.class);
        waits(new PointExpiry(null, null, transactions, restrictions)::run, transactions);
    }

    @Test
    void giveawaysAreNotDrawn() {
        var giveaways = mock(GiveawayRepository.class);
        waits(new GiveawayDraw(giveaways, null, null, null, null, null, null, null, null, restrictions, null)::drawDue, giveaways);
    }

    @Test
    void mailingsAreNotSent() {
        var campaigns = mock(MarketingCampaignRepository.class);
        waits(new MarketingWorker(campaigns, null, null, null, null, null, null, restrictions, true)::work, campaigns);
    }
}
