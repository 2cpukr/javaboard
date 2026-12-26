package com.javaboard.service.storage;

import com.javaboard.domain.common.ImageType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Dimension;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** A stored picture's width and height (attachments, popup images, banners). */
public final class ImageDimensions {

    private static final Logger log = LoggerFactory.getLogger(ImageDimensions.class);

    private ImageDimensions() {
    }

    /**
     * The size the picture is shown in, so a photo taken upright is taller than wide ({@link PhotoOrientation}): read
     * from its header without decoding it (WebP from its own header); empty when unknown.
     */
    public static Optional<Dimension> of(Path path) {
        return stored(path).filter(size -> size.width > 0 && size.height > 0)
                .map(size -> PhotoOrientation.of(path).sideways() ? new Dimension(size.height, size.width) : size);
    }

    private static Optional<Dimension> stored(Path path) {
        try (InputStream in = Files.newInputStream(path)) {
            var webp = ImageType.webpSize(in.readNBytes(ImageType.WEBP_HEAD_LENGTH));
            if (webp.isPresent()) {
                return webp.map(size -> new Dimension(size[0], size[1]));
            }
        } catch (IOException e) {
            return Optional.empty();
        }
        try {
            return ImageReaders.withReader(path, reader -> new Dimension(reader.getWidth(0), reader.getHeight(0)));
        } catch (IOException | RuntimeException e) {
            log.debug("Could not read an image's size: {}", e.toString());
            return Optional.empty();
        }
    }
}
