package com.javaboard.service.banner;

import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * The line that asks a visitor to allow the site in their ad blocker (setting {@value #KEY}, empty: none is shown), where
 * an AdSense unit is blocked and its place has no image banner to show instead: once on a page, with a link to how it is
 * done in each browser ({@code site-ui/slots.js}, {@code site-ui/slot-help.js}). Changed on the banner slots screen.
 * Google's policy: a text beside its ads must not ask to look at them, press them or support the site.
 */
@Component("blockedAdNotice")
public class BlockedAdNotice implements SiteSettingDefinitions {

    public static final String KEY = "banner.blocked_notice";
    public static final int MAX_LENGTH = 100;
    private static final String FIRST = "이 사이트는 광고로 운영됩니다. 광고 차단기에서 이 사이트를 허용해 주세요.";

    private final CachedSetting<String> text;
    /** Asked for only when saving: the service itself collects every module's settings, these included. */
    private final ObjectProvider<SiteSettingService> settings;

    public BlockedAdNotice(SettingCache cache, ObjectProvider<SiteSettingService> settings) {
        this.text = cache.of(KEY, BlockedAdNotice::tidy, FIRST);
        this.settings = settings;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BANNER;
    }

    @Override
    public String settingsPage() {
        return "/admin/banner-slots";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", FIRST,
                "애드센스가 광고 차단기에 막히고 그 자리에 대신 나올 이미지 배너도 없을 때 보이는 부탁 한 줄(" + MAX_LENGTH
                        + "자까지, 한 화면에 한 번, 비우면 보이지 않음)",
                BlockedAdNotice::tidy, "부탁 문구는 " + MAX_LENGTH + "자까지 쓸 수 있습니다."));
    }

    /** The line, or an empty string when none is to be shown. */
    @Transactional(readOnly = true)
    public String text() {
        return text.get();
    }

    /** Saves a new line (checked and audited as SITE_SETTING_UPDATE). */
    @Transactional
    public void change(String line) {
        settings.getObject().updateSetting("text", new SiteSettingUpdateRequest(KEY, line));
    }

    /** On one line; empty when it is too long. */
    private static Optional<String> tidy(String value) {
        return Optional.of(value == null ? "" : value.strip().replaceAll("\\s+", " ")).filter(line -> line.length() <= MAX_LENGTH);
    }
}
