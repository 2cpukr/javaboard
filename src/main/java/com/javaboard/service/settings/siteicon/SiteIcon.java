package com.javaboard.service.settings.siteicon;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The site icon (파비콘, setting {@code site.icon}): the file name of the 192px PNG the administrator uploaded on the
 * site settings screen ({@link SiteIconService}), empty for the bundled javaboard icon. Every page's head reads it as
 * {@code ${@siteIcon.url()}} ({@code fragments/site-icon :: links}), kept in memory for
 * {@code javaboard.site.icon-cache-ttl} (default 60s) and dropped as soon as the setting is saved.
 */
@Component("siteIcon")
public class SiteIcon implements SiteSettingDefinitions {

    public static final String KEY = "site.icon";

    /** The names {@link SiteIconService} gives: a stored PNG. */
    private static final Pattern FILE = Pattern.compile("^[0-9a-f]{32}\\.png$");

    private final CachedSetting<String> setting;
    private final SiteIconStore store;

    public SiteIcon(SiteSettingRepository repository, SiteIconStore store,
                    @Value("${javaboard.site.icon-cache-ttl:60s}") Duration cacheTtl) {
        this.store = store;
        this.setting = new CachedSetting<>(repository, KEY, value -> Optional.of(value.strip()), "", cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SITE;
    }

    @Override
    public String settingsPage() {
        return "/admin/settings#site-icon";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", "",
                "사이트 아이콘(파비콘): 브라우저 탭, 즐겨찾기, 휴대폰 홈 화면에 보이는 아이콘. \"수정\"에서 그림을 올림(192×192 PNG로 바꿔 씀). 비우면 기본 아이콘",
                this::check, "사이트 아이콘은 \"수정\"을 눌러 그림을 올리세요."));
    }

    /** Where pages load the icon from; {@code null} for the bundled one. */
    @Transactional(readOnly = true)
    public String url() {
        String name = setting.get();
        return name.isEmpty() ? null : store.urlOf(name);
    }

    public void evict() {
        setting.evict();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            evict();
        }
    }

    /** Empty, or the name of an icon this site stored (a typed name of a missing or other file is refused). */
    private Optional<String> check(String value) {
        String name = value == null ? "" : value.strip();
        if (name.isEmpty()) {
            return Optional.of("");
        }
        return FILE.matcher(name).matches() && store.exists(name) ? Optional.of(name) : Optional.empty();
    }
}
