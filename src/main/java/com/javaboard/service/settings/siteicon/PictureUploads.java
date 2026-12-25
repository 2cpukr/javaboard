package com.javaboard.service.settings.siteicon;

import com.javaboard.domain.common.ImageType;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Puts a picture the site redrew in {@link SiteIconStore} and its name into a setting, through
 * {@link SiteSettingService} (checked, audited as {@code SITE_SETTING_UPDATE}); the old file goes once that commits. A
 * new name each time, so browsers that kept the old picture load the new one.
 */
@Component
public class PictureUploads {

    private final SiteIconStore store;
    private final SiteSettingService settings;

    public PictureUploads(SiteIconStore store, SiteSettingService settings) {
        this.store = store;
        this.settings = settings;
    }

    /** Returns the new picture's address; {@code oldUrl} is the one it replaces, or {@code null}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public String replace(String key, String oldUrl, byte[] picture, ImageType type) {
        String name = store.store(picture, type);
        settings.updateSetting(new SiteSettingUpdateRequest(key, name));
        store.deleteAfterCommit(oldUrl == null ? null : oldUrl.substring(SiteIconStore.URL_PREFIX.length()));
        return store.urlOf(name);
    }
}
