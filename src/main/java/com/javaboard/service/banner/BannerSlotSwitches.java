package com.javaboard.service.banner;

import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.Set;

/**
 * An administrator switches a banner slot off and on, and chooses whether its banners take turns
 * ({@link BannerSlotSettings}). Saving goes through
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
        save(BannerSlotSettings.KEY, settings.off(), slot, !on);
    }

    /** Whether the banners of {@code slot} take turns, or its first one stays. */
    @Transactional
    public void changeTurns(String slot, boolean turns) {
        save(BannerSlotSettings.FIXED_KEY, settings.fixed(), slot, !turns);
    }

    /** The setting's slots with this one among them or not. */
    private void save(String key, Set<BannerSlot> slots, String slot, boolean among) {
        var place = BannerSlot.of(slot).orElseThrow(() ->
                new BusinessException(HttpStatus.NOT_FOUND, "없는 배너 위치입니다."));
        var changed = EnumSet.noneOf(BannerSlot.class);
        changed.addAll(slots);
        if (among) {
            changed.add(place);
        } else {
            changed.remove(place);
        }
        siteSettingService.updateSetting(new SiteSettingUpdateRequest(key, BannerSlotSettings.format(changed)));
    }
}
