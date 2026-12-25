package com.javaboard.service.settings.siteicon;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;

import java.util.Optional;

/**
 * A setting that holds the file name of a picture kept in {@link SiteIconStore} (the site icon, the site's share
 * picture), empty for none. A named file that is not there (the database was moved without {@code data/}) counts as none.
 */
public final class PictureSetting {

    private final CachedSetting<String> setting;
    private final SiteIconStore store;

    public PictureSetting(String key, SettingCache cache, SiteIconStore store) {
        this.store = store;
        this.setting = cache.of(key, value -> Optional.of(value.strip()).filter(store::exists), "");
    }

    /** The file's name; {@code null} for none. */
    String name() {
        String name = setting.get();
        return name.isEmpty() ? null : name;
    }

    /** Where pages load the picture from; {@code null} for none. */
    public String url() {
        return store.urlOf(name());
    }

    void evict() {
        setting.evict();
    }

    /** Empty, or the name of a picture this site stored (a typed name of a missing or other file is refused). */
    public Optional<String> check(String value) {
        String name = value == null ? "" : value.strip();
        return name.isEmpty() || store.exists(name) ? Optional.of(name) : Optional.empty();
    }
}
