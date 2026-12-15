package com.javaboard.service.settings.siteicon;

import com.javaboard.service.storage.PublicImageStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

import java.nio.file.Path;

/**
 * The site icon (파비콘) the administrator uploads ({@link PublicImageStore}), kept in the banner image folder
 * ({@code javaboard.banner.upload-dir}, so no folder of its own to set up), served at {@code /site-icons/<name>}.
 */
@Component
public class SiteIconStore extends PublicImageStore {

    public static final String URL_PREFIX = "/site-icons/";

    public SiteIconStore(@Value("${javaboard.banner.upload-dir:./data/banners}") Path directory) {
        super(directory, DataSize.ofKilobytes(SiteIconService.MAX_KB), URL_PREFIX);
    }
}
