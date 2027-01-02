package com.javaboard.service.banner;

import com.javaboard.domain.common.ImageType;
import com.javaboard.dto.banner.BannerImageView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.storage.ImageDimensions;
import com.javaboard.service.storage.PublicImageStore;
import com.javaboard.service.storage.SmallerFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.awt.Dimension;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Banner images ({@link PublicImageStore}) in {@code javaboard.banner.upload-dir}, up to
 * {@code javaboard.banner.max-image-size}, served at {@code /site-images/<name>}. The address avoids words such as
 * "banner" or "ad" that ad blockers' filter lists look for, so the site's own banners are not hidden.
 * <p>
 * A PNG or JPEG is kept as it was uploaded, and with it the same picture in a smaller file when there is one
 * ({@link SmallerFile}), {@code <name>.webp}: pages and the app show that one, the admin screens the uploaded one. The
 * two go together ({@link #delete}, {@link BannerImageCleanup}).
 */
@Component
public class BannerImageStore extends PublicImageStore {

    public static final String URL_PREFIX = "/site-images/";

    private static final Logger log = LoggerFactory.getLogger(BannerImageStore.class);

    /** The sizes looked for so far; a name always stands for the same picture. */
    private final Map<String, Optional<Dimension>> sizes = new ConcurrentHashMap<>();

    /** The files shown for the images so far; the smaller one is there from the upload on or never. */
    private final Map<String, String> shown = new ConcurrentHashMap<>();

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

    /** Where pages take the image from: its smaller file, or the uploaded one when it has none. */
    public String shownUrl(String imageFile) {
        return imageFile == null ? null
                : url(shown.computeIfAbsent(imageFile, name -> exists(smaller(name)) ? smaller(name) : name));
    }

    /** Keeps an uploaded banner image under a new name, with its smaller file; one at a time, each is decoded whole. */
    public synchronized BannerImageView upload(MultipartFile file) {
        String name = withSmaller(store(file));
        return new BannerImageView(name, url(name));
    }

    /** Keeps a picture the store has checked before (a copy of one) under a new name, with its smaller file; returns the name. */
    public synchronized String storeWithSmaller(byte[] content, ImageType kind) {
        return withSmaller(store(content, kind));
    }

    private String withSmaller(String name) {
        find(name).flatMap(image -> SmallerFile.of(image.path())).ifPresent(content -> keepSmaller(name, content));
        return name;
    }

    /** Keeps a copy of a stored image under a new name; 409 when its file is gone. */
    public String copy(String imageFile) {
        var image = find(imageFile)
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "imageFile", "배너 이미지가 없습니다."));
        try {
            return storeWithSmaller(Files.readAllBytes(image.path()), ImageType.byExtension(imageFile).orElseThrow());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The image is shown as it was uploaded when its smaller file cannot be written. */
    private void keepSmaller(String imageFile, byte[] content) {
        try {
            write(smaller(imageFile), content);
        } catch (IllegalStateException e) {
            log.warn("Could not keep the smaller file of a banner image: {}", e.toString());
        }
    }

    /** The name of an image's smaller file, whether there is one or not; a WebP's own name. */
    static String smaller(String imageFile) {
        return withoutType(imageFile) + ImageType.WEBP.extension();
    }

    /** What an image and its smaller file have in common. */
    static String withoutType(String imageFile) {
        return imageFile.substring(0, imageFile.lastIndexOf('.') + 1);
    }

    @Override
    public void delete(String imageFile) {
        super.delete(imageFile);
        super.delete(smaller(imageFile));
    }

    @Override
    public void deleteAfterCommit(String imageFile) {
        if (imageFile != null) {
            super.deleteAfterCommit(imageFile);
            super.deleteAfterCommit(smaller(imageFile));
        }
    }
}
