package com.javaboard.service.settings.siteicon;

import com.javaboard.domain.common.ImageType;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.service.settings.SiteSettingService;
import com.javaboard.service.storage.UploadedPicture;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Set;

/**
 * Uploads and removes the site icon (사이트 설정 > 사이트 아이콘). An upload is a PNG, JPEG, GIF or WebP up to
 * {@value #MAX_KB}KB; the site redraws it as a {@value #SIZE}px square PNG (a non-square picture is centred on a
 * transparent square), which browsers use for tabs, bookmarks and phone home screens. The new name goes into the
 * setting {@link SiteIcon#KEY} through {@link SiteSettingService} (checked, audited as {@code SITE_SETTING_UPDATE});
 * the old file goes once that commits. A new name each time, so browsers that kept the old icon load the new one.
 */
@Service
public class SiteIconService {

    static final int MAX_KB = 1024;
    static final int SIZE = 192;
    private static final int MAX_SIDE = 4_000;
    private static final Set<ImageType> ACCEPTED = Set.of(ImageType.PNG, ImageType.JPEG, ImageType.GIF, ImageType.WEBP);

    private final SiteIconStore store;
    private final SiteIcon siteIcon;
    private final SiteSettingService settings;

    public SiteIconService(SiteIconStore store, SiteIcon siteIcon, SiteSettingService settings) {
        this.store = store;
        this.siteIcon = siteIcon;
        this.settings = settings;
    }

    /** Replaces the icon with the uploaded picture (400 on field {@code file} when it is not one we take). */
    @Transactional
    public String upload(MultipartFile file) {
        var picture = UploadedPicture.read(file, "아이콘", MAX_KB * 1024L, ACCEPTED, MAX_SIDE);
        byte[] png = UploadedPicture.png(UploadedPicture.fit(picture, SIZE, SIZE, SIZE, SIZE));
        String old = current();
        String name = store.store(png, ImageType.PNG);
        save(name);
        store.deleteAfterCommit(old);
        return store.urlOf(name);
    }

    /** Goes back to the bundled javaboard icon (nothing when no icon was uploaded). */
    @Transactional
    public void remove() {
        String old = current();
        if (old != null) {
            save("");
            store.deleteAfterCommit(old);
        }
    }

    private String current() {
        String url = siteIcon.url();
        return url == null ? null : url.substring(SiteIconStore.URL_PREFIX.length());
    }

    private void save(String name) {
        settings.updateSetting(new SiteSettingUpdateRequest(SiteIcon.KEY, name, null, null));
    }
}
