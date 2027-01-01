package com.javaboard.service.settings.sharepicture;

import com.javaboard.config.custom.CustomFiles;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.settings.siteicon.PictureSetting;
import com.javaboard.service.settings.siteicon.SiteIcon;
import com.javaboard.service.settings.siteicon.SiteIconStore;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * The picture that stands for the site in a link preview (Open Graph {@code og:image}) of a page without a picture of
 * its own: the home page and the board lists ({@code fragments/site-share :: site}), a post without a picture
 * ({@code PostShares}) and every other page ({@code fragments/site-share :: page}). Without one, a messenger picks any
 * picture on the page, such as a banner. It is the one the administrator uploaded (setting {@code site.share_picture},
 * {@link SharePictureService}), else the site repository's own file ({@code custom/static/site-ui/share-picture.png}),
 * else the uploaded site icon, else the bundled javaboard picture. Never WebP, which KakaoTalk does not take; 1200x630
 * with the logo in the middle, since KakaoTalk crops it to 2:1.
 */
@Component("sharePicture")
public class SharePicture implements SiteSettingDefinitions {

    public static final String KEY = "site.share_picture";
    private static final String FILE = "share-picture.png";
    static final String BUNDLED_URL = "/site-ui/" + FILE;

    private final PictureSetting setting;
    private final SiteIcon siteIcon;
    private final boolean siteFile;

    public SharePicture(SettingCache cache, SiteIconStore store, SiteIcon siteIcon, CustomFiles files) {
        this.setting = new PictureSetting(KEY, cache, store);
        this.siteIcon = siteIcon;
        this.siteFile = files.hasOwn(FILE);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SITE;
    }

    @Override
    public String settingsPage() {
        return "/admin/settings#share-picture";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", "",
                "사이트 공유 그림: 사이트 주소를 카카오톡 등에 보낼 때 나오는 그림(사진이 있는 글은 그 사진). 비우면 사이트 아이콘, 그것도 없으면 기본 로고",
                setting::check, "사이트 공유 그림은 \"수정\"을 눌러 그림을 올리세요."));
    }

    /** The picture's path on this site; never {@code null}. */
    @Transactional(readOnly = true)
    public String url() {
        return Optional.ofNullable(uploadedUrl()).orElseGet(() ->
                siteFile ? BUNDLED_URL : Optional.ofNullable(siteIcon.url()).orElse(BUNDLED_URL));
    }

    /** The uploaded picture's path; {@code null} while none is. */
    @Transactional(readOnly = true)
    public String uploadedUrl() {
        return setting.url();
    }
}
