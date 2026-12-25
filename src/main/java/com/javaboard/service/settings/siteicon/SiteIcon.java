package com.javaboard.service.settings.siteicon;

import com.javaboard.config.custom.CustomFiles;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * The site icon (파비콘, setting {@code site.icon}): the file name of the 192px PNG the administrator uploaded on the
 * site settings screen ({@link SiteIconService}), empty for the bundled javaboard icon. Every page's head reads it as
 * {@code ${@siteIcon.url()}} ({@code fragments/site-icon :: links}), kept in memory for
 * {@code javaboard.settings.cache-ttl} (default 60s) and dropped as soon as the setting is saved. A named file that is not
 * there counts as empty ({@link PictureSetting}). The message window
 * shows the site's own icon as its mark ({@link #ownUrl()}).
 */
@Component("siteIcon")
public class SiteIcon implements SiteSettingDefinitions {

    public static final String KEY = "site.icon";
    private static final String FILE_192 = "icons/favicon-192.png";
    /** Where the bundled 192px icon is served, or the one a site repository put in its place. */
    public static final String BUNDLED_URL = "/site-ui/" + FILE_192;

    private final PictureSetting setting;
    private final boolean siteFile;

    public SiteIcon(SettingCache cache, SiteIconStore store, CustomFiles files) {
        this.siteFile = files.hasOwn(FILE_192);
        this.setting = new PictureSetting(KEY, cache, store);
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
                setting::check, "사이트 아이콘은 \"수정\"을 눌러 그림을 올리세요."));
    }

    /** Where pages load the icon from; {@code null} for the bundled one. */
    @Transactional(readOnly = true)
    public String url() {
        return setting.url();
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
}
