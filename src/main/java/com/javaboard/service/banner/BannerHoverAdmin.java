package com.javaboard.service.banner;

import com.javaboard.domain.banner.BannerHover;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;

/**
 * The administrator's choice of a banner slot's mouse effect ({@link BannerHoverSettings}). Saving goes through
 * {@link SiteSettingService}, so it is audited as {@code SITE_SETTING_UPDATE} like any setting.
 */
@Service
public class BannerHoverAdmin {

    private final BannerHoverSettings settings;
    private final SiteSettingService siteSettingService;

    public BannerHoverAdmin(BannerHoverSettings settings, SiteSettingService siteSettingService) {
        this.settings = settings;
        this.siteSettingService = siteSettingService;
    }

    /** Gives {@code slot} the effect {@code hover}; the other slots keep theirs. */
    @Transactional
    public void change(String slot, String hover) {
        var place = BannerSlot.of(slot).orElseThrow(() ->
                new BusinessException(HttpStatus.NOT_FOUND, "없는 배너 위치입니다."));
        var effect = BannerHover.of(hover).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, "hover", "효과를 목록에서 고르세요."));
        var effects = new EnumMap<BannerSlot, BannerHover>(BannerSlot.class);
        effects.putAll(settings.all());
        effects.put(place, effect);
        siteSettingService.updateSetting(
                new SiteSettingUpdateRequest(BannerHoverSettings.KEY, BannerHoverSettings.format(effects)));
    }
}
