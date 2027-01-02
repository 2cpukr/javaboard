package com.javaboard.dto.marketing;

import com.javaboard.dto.common.PageNavigation;

import java.time.LocalDate;
import java.util.List;

/** What the marketing admin screens show. */
public final class MarketingViews {

    private MarketingViews() {
    }

    /**
     * One mailing in the list (and at the top of its own page). {@code kind} is MARKETING or NOTICE ({@code kindLabel}
     * "마케팅", "공지"); {@code expiresOn} is the last day members see a notice ("2027-01-30"), or null. {@code recall}
     * says where taking it back is ("회수 중", "회수함 · 120건", "기간 끝나 지움 · 120건"), or null when it was not asked back; {@code successRate} is as in {@link Totals}.
     */
    public record Campaign(Long id, String kind, String kindLabel, String expiresOn, String channel, String audience, String title, String status, String statusLabel,
                           String sendAt, int sent, int failed, String finishedAt, boolean cancelable, boolean deletable,
                           boolean stoppable, boolean recallable, String recall, String successRate) {
    }

    /** Totals over the mailings shown: how many went to anyone, members reached, failures, and the share reached ("98.5%", or "-"). */
    public record Totals(long campaigns, long sent, long failed, String successRate) {
    }

    /** One member a mailing could not reach. */
    public record Failure(Long campaignId, String title, String channel, String member, String reason, String at) {
    }

    /** The mailings that ended in the period searched. */
    public record CampaignPage(List<Campaign> items, PageNavigation navigation, long total) {
    }

    /** What the results are searched by, as it applies: {@code kind} is MARKETING, NOTICE or empty for both. */
    public record Search(LocalDate from, LocalDate to, String kind, String title) {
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
