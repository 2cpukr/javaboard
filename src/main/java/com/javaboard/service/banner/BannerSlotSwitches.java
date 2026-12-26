package com.javaboard.service.banner;

import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;

/**
 * An administrator switches a banner slot off and on ({@link BannerSlotSettings}). Saving goes through
 * {@link SiteSettingService}, so it is audited as {@code SITE_SETTING_UPDATE} like any setting.
 */
@Service
public class BannerSlotSwitches {

    private final BannerSlotSettings settings;
    private final SiteSettingService siteSettingService;

    public BannerSlotSwitches(BannerSlotSettings settings, SiteSettingService siteSettingService) {
        this.settings = settings;
        this.siteSettingService = siteSettingService;
    }

    /** Shows the banners of {@code slot} or none of them; the other slots, the groups and the banners stay as they are. */
    @Transactional
    public void change(String slot, boolean on) {
        var place = BannerSlot.of(slot).orElseThrow(() ->
                new BusinessException(HttpStatus.NOT_FOUND, "없는 배너 위치입니다."));
        var off = EnumSet.noneOf(BannerSlot.class);
        off.addAll(settings.off());
        if (on) {
            off.remove(place);
        } else {
            off.add(place);
        }
        siteSettingService.updateSetting(new SiteSettingUpdateRequest(BannerSlotSettings.KEY, BannerSlotSettings.format(off)));
    }
}
