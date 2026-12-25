package com.javaboard.service.settings.siteicon;

import com.javaboard.config.custom.CustomFiles;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The site icon (파비콘, setting {@code site.icon}): the file name of the 192px PNG the administrator uploaded on the
 * site settings screen ({@link SiteIconService}), empty for the bundled javaboard icon. Every page's head reads it as
 * {@code ${@siteIcon.url()}} ({@code fragments/site-icon :: links}), kept in memory for
 * {@code javaboard.settings.cache-ttl} (default 60s) and dropped as soon as the setting is saved. A named file that is not
 * there (the database was moved to a new install without {@code data/}) counts as empty. The message window
 * shows the site's own icon as its mark ({@link #ownUrl()}).
 */
@Component("siteIcon")
public class SiteIcon implements SiteSettingDefinitions {

    public static final String KEY = "site.icon";
    private static final String FILE_192 = "icons/favicon-192.png";
    /** Where the bundled 192px icon is served, or the one a site repository put in its place. */
    public static final String BUNDLED_URL = "/site-ui/" + FILE_192;

    /** The names {@link SiteIconService} gives: a stored PNG. */
    private static final Pattern FILE = Pattern.compile("^[0-9a-f]{32}\\.png$");

    private final CachedSetting<String> setting;
    private final SiteIconStore store;
    private final boolean siteFile;

    public SiteIcon(SettingCache cache, SiteIconStore store, CustomFiles files) {
        this.store = store;
        this.siteFile = files.hasOwn(FILE_192);
        this.setting = cache.of(KEY, this::stored, "");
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
                "사이트 아이콘(파비콘) 파일. 비우면 기본 아이콘",
                this::check, "사이트 아이콘은 \"수정\"을 눌러 그림을 올리세요."));
    }

    /** Where pages load the icon from; {@code null} for the bundled one. */
    @Transactional(readOnly = true)
    public String url() {
        String name = setting.get();
        return name.isEmpty() ? null : store.urlOf(name);
    }

    /**
     * The icon that is this site's own, to show as its mark: the uploaded one, else its repository's file
     * ({@code custom/static/site-ui/icons/favicon-192.png}); {@code null} for a site that has only javaboard's.
     */
    @Transactional(readOnly = true)
    public String ownUrl() {
        var uploaded = url();
        return uploaded == null && siteFile ? BUNDLED_URL : uploaded;
    }

    public void evict() {
        setting.evict();
    }

    /** The name while its file is there, so that a lost file gives the bundled icon instead of a broken picture. */
    private Optional<String> stored(String value) {
        return Optional.of(value.strip()).filter(store::exists);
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
