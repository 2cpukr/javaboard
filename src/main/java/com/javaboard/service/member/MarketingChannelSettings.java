package com.javaboard.service.member;

import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The ways to receive marketing information the site offers (setting {@value #KEY}, ids of {@link MarketingChannel}
 * joined with commas): only these are shown on the sign-up form, the member's page and the app. An administrator ticks
 * them on the policies screen beside the marketing consent; at first only 알림·쪽지, which javaboard sends itself
 * (e-mail and SMS lists a site sends another way can be ticked too). At least one stays ticked
 * ({@link MarketingChannelAdmin}).
 */
@Component
public class MarketingChannelSettings implements SiteSettingDefinitions {

    public static final String KEY = "marketing.channels";
    static final String DEFAULT = "notification,message";

    private final SiteSettingRepository settings;

    public MarketingChannelSettings(SiteSettingRepository settings) {
        this.settings = settings;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.POLICY;
    }

    @Override
    public String settingsPage() {
        return "/admin/policies";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", DEFAULT,
                "마케팅 정보를 받을 방법 중 가입·마이페이지·앱에 보일 것(email, sms, notification, message를 쉼표로)",
                MarketingChannelSettings::normalize, "email, sms, notification, message 중 하나 이상을 쉼표로 이어 쓰세요."));
    }

    /** The ways offered now, in their usual order. */
    @Transactional(readOnly = true)
    public List<MarketingChannel> inUse() {
        var stored = settings.findById(KEY).map(SiteSetting::getSettingValue).flatMap(MarketingChannelSettings::normalize)
                .orElse(DEFAULT);
        return parse(stored);
    }

    /** {@code value} in its stored form (known ids in the usual order), or empty when an id is unknown or none is given. */
    static Optional<String> normalize(String value) {
        var ids = Arrays.stream(value == null ? new String[0] : value.split(","))
                .map(String::strip).map(String::toLowerCase).filter(id -> !id.isEmpty()).toList();
        if (ids.isEmpty() || ids.stream().anyMatch(id -> MarketingChannel.of(id).isEmpty())) {
            return Optional.empty();
        }
        return Optional.of(Arrays.stream(MarketingChannel.values()).map(MarketingChannel::id).filter(ids::contains)
                .collect(Collectors.joining(",")));
    }

    private static List<MarketingChannel> parse(String stored) {
        var ids = List.of(stored.split(","));
        return Arrays.stream(MarketingChannel.values()).filter(channel -> ids.contains(channel.id())).toList();
    }
}
