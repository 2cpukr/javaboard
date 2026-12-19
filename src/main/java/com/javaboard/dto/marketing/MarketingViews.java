package com.javaboard.dto.marketing;

import com.javaboard.dto.common.PageNavigation;

import java.util.List;

/** What the marketing admin screens show. */
public final class MarketingViews {

    private MarketingViews() {
    }

    /** One mailing in the list (and at the top of its own page). */
    public record Campaign(Long id, String channel, String audience, String title, String status, String statusLabel,
                           String sendAt, int sent, int failed, String finishedAt, boolean cancelable, boolean deletable) {
    }

    /** Totals over every mailing: how many, members reached, failures, and the share reached ("98.5%", or "-"). */
    public record Totals(long campaigns, long sent, long failed, String successRate) {
    }

    /** One member a mailing could not reach. */
    public record Failure(Long campaignId, String title, String channel, String member, String reason, String at) {
    }

    public record CampaignPage(List<Campaign> items, PageNavigation navigation, Totals totals) {
    }

    public record FailurePage(List<Failure> items, PageNavigation navigation, long total) {
    }

    /** A way of sending; {@code ready} false shows it as "준비 중" (no sender yet). */
    public record Channel(String value, String label, boolean ready) {
    }

    /** A choice of the form (a level or a group). */
    public record Choice(String value, String label) {
    }
}
