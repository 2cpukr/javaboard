package com.javaboard.service.banner;

import com.javaboard.dto.banner.BannerImageView;
import com.javaboard.service.storage.ImageDimensions;
import com.javaboard.service.storage.PublicImageStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.awt.Dimension;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Banner images ({@link PublicImageStore}) in {@code javaboard.banner.upload-dir}, up to
 * {@code javaboard.banner.max-image-size}, served at {@code /site-images/<name>}. The address avoids words such as
 * "banner" or "ad" that ad blockers' filter lists look for, so the site's own banners are not hidden; the older
 * {@code /banner-images/<name>} still answers, for pages and links made before.
 */
@Component
public class BannerImageStore extends PublicImageStore {

    public static final String URL_PREFIX = "/site-images/";

    /** The address used before; still served. */
    public static final String OLD_URL_PREFIX = "/banner-images/";

    /** The sizes looked for so far; a name always stands for the same picture. */
    private final Map<String, Optional<Dimension>> sizes = new ConcurrentHashMap<>();

    public BannerImageStore(@Value("${javaboard.banner.upload-dir:./data/banners}") Path directory,
                            @Value("${javaboard.banner.max-image-size:2MB}") DataSize maxSize) {
        super(directory, maxSize, URL_PREFIX);
    }

    public static String url(String imageFile) {
        return imageFile == null ? null : URL_PREFIX + imageFile;
    }

    /** The image's width and height as a page shows it, looked for in its file once; empty for no image or an unknown size. */
    public Optional<Dimension> sizeOf(String imageFile) {
        return imageFile == null ? Optional.empty() : sizes.computeIfAbsent(imageFile,
                name -> find(name).flatMap(image -> ImageDimensions.of(image.path())));
    }

    /** Keeps an uploaded banner image under a new name. */
    public BannerImageView upload(MultipartFile file) {
        String name = store(file);
        return new BannerImageView(name, url(name));
    }
}
