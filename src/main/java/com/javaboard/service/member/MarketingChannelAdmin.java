package com.javaboard.service.member;

import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.dto.member.MarketingChannelView;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * The administrator's choice of the ways to receive marketing information the site offers
 * ({@link MarketingChannelSettings}), on the policies screen. Saving goes through {@link SiteSettingService}, so it is
 * audited as {@code SITE_SETTING_UPDATE} like any setting.
 */
@Service
public class MarketingChannelAdmin {

    private final MarketingChannelSettings settings;
    private final SiteSettingService siteSettingService;

    public MarketingChannelAdmin(MarketingChannelSettings settings, SiteSettingService siteSettingService) {
        this.settings = settings;
        this.siteSettingService = siteSettingService;
    }

    /** Every way, marked where the site offers it. */
    @Transactional(readOnly = true)
    public List<MarketingChannelView> all() {
        var inUse = settings.inUse();
        return Arrays.stream(MarketingChannel.values())
                .map(channel -> new MarketingChannelView(channel.id(), channel.label(), inUse.contains(channel)))
                .toList();
    }

    /** Offers the ways in {@code ids}; unknown ids or none at all are refused (400). */
    @Transactional
    public List<MarketingChannelView> save(Collection<String> ids) {
        siteSettingService.updateSetting(new SiteSettingUpdateRequest(MarketingChannelSettings.KEY,
                String.join(",", ids), "STRING", null));
        return all();
    }
}
