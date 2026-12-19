package com.javaboard.service.giveaway;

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
 * cannot become a sale).
 */
@Component
public class GiveawaySettings implements SiteSettingDefinitions {

    public static final String FEE_KEY = "giveaway.loser_fee_percent";
    public static final int DEFAULT_FEE_PERCENT = 20;

    private final CachedSetting<Integer> feePercent;

    public GiveawaySettings(SiteSettingRepository settings,
                            @Value("${javaboard.member.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.feePercent = new CachedSetting<>(settings, FEE_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, 100, DEFAULT_FEE_PERCENT)),
                DEFAULT_FEE_PERCENT, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return "포인트";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(FEE_KEY, DEFAULT_FEE_PERCENT, 0, 100,
                "나눔에 당첨되지 않은 신청자가 내는 포인트 (당첨자 차감 포인트의 %, 글쓴이에게 감, 기본 "
                        + DEFAULT_FEE_PERCENT + ")",
                "나눔 미당첨 비율은 0~100 사이의 정수로 입력하세요."));
    }

    /** The site's rate, in percent. */
    public int feePercent() {
        return feePercent.get();
    }

    /** A non-winner's fee for a giveaway whose winners pay {@code cost}, rounded down. */
    public long loserFee(long cost) {
        return cost * feePercent.get() / 100;
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (FEE_KEY.equals(event.key())) {
            feePercent.evict();
        }
    }
}
