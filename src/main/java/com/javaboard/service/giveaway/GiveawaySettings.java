package com.javaboard.service.giveaway;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * What an applicant who does not win a giveaway pays, as a percent of what a winner pays (site setting
 * {@value #FEE_KEY}, group "포인트", default {@value #DEFAULT_FEE_PERCENT}); it goes to the giveaway's author. Fixed on
 * each giveaway when it is made (user decision 2026-12-19: with one applicant the author gets nothing, so a giveaway
 * cannot become a sale). What a winner may be made to pay is capped by {@value #MAX_COST_KEY} (default
 * {@value #DEFAULT_MAX_COST}; review 2026-12-19: a high cost let a fake giveaway gather fees, the user lets the
 * administrator set it).
 */
@Component
public class GiveawaySettings implements SiteSettingDefinitions {

    public static final String FEE_KEY = "giveaway.loser_fee_percent";
    public static final int DEFAULT_FEE_PERCENT = 20;
    public static final String MAX_COST_KEY = "giveaway.max_cost_points";
    public static final int DEFAULT_MAX_COST = 10_000;
    public static final int MAX_COST_LIMIT = 1_000_000;

    private final CachedSetting<Integer> feePercent;
    private final CachedSetting<Integer> maxCost;

    public GiveawaySettings(SiteSettingRepository settings,
                            @Value("${javaboard.member.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.feePercent = new CachedSetting<>(settings, FEE_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, 100, DEFAULT_FEE_PERCENT)),
                DEFAULT_FEE_PERCENT, cacheTtl);
        this.maxCost = new CachedSetting<>(settings, MAX_COST_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX_COST_LIMIT, DEFAULT_MAX_COST)),
                DEFAULT_MAX_COST, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.POINT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(FEE_KEY, DEFAULT_FEE_PERCENT, 0, 100,
                "나눔에 당첨되지 않은 신청자가 내는 포인트 (당첨자 차감 포인트의 %, 글쓴이에게 감, 기본 "
                        + DEFAULT_FEE_PERCENT + ")",
                "나눔 미당첨 비율은 0~100 사이의 정수로 입력하세요."),
                SiteSettingDefinition.number(MAX_COST_KEY, DEFAULT_MAX_COST, 0, MAX_COST_LIMIT,
                        "나눔 차감 포인트 상한 (글쓴이가 정할 수 있는 당첨자 차감 포인트 최대, 0이면 차감 포인트 없이만, 기본 "
                                + DEFAULT_MAX_COST + ")",
                        "나눔 차감 포인트 상한은 0~" + MAX_COST_LIMIT + " 사이의 정수로 입력하세요."));
    }

    /** The site's rate, in percent. */
    public int feePercent() {
        return feePercent.get();
    }

    /** The most a giveaway may make each winner pay. */
    public int maxCost() {
        return maxCost.get();
    }

    /** A non-winner's fee for a giveaway whose winners pay {@code cost}, rounded down. */
    public long loserFee(long cost) {
        return cost * feePercent.get() / 100;
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (FEE_KEY.equals(event.key())) {
            feePercent.evict();
        } else if (MAX_COST_KEY.equals(event.key())) {
            maxCost.evict();
        }
    }
}
