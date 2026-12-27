package com.javaboard.service.storage;

import com.javaboard.domain.common.ImageType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The same picture, as large and as transparent, in a smaller file: a PNG or JPEG written again as WebP, the way (lossy
 * or exact) that comes out smaller. A picture that moves (GIF, animated PNG) and one that is WebP already stay as they
 * are.
 */
public final class SmallerFile {

    /** High enough that small letters in a banner look the same. */
    static final float QUALITY = 0.9f;
    /** Fewer bytes saved than this are not worth another file. */
    static final int WORTH_BYTES = 1024;

    private static final Logger log = LoggerFactory.getLogger(SmallerFile.class);

    private SmallerFile() {
    }

    /** The smaller file; empty when there is none, the picture moves, is too large to decode or cannot be drawn the same. */
    public static Optional<byte[]> of(Path picture) {
        try {
            var type = type(picture).orElse(null);
            if (type != ImageType.JPEG && (type != ImageType.PNG || !PngChunks.drawsTheSame(picture))) {
                return Optional.empty();
            }
            var size = ImageDimensions.of(picture).orElse(null);
            if (size == null || (long) size.width * size.height > ImageReaders.MAX_WEBP_PIXELS) {
                return Optional.empty();
            }
            var image = ImageReaders.readScaled(picture, size.width).orElse(null);
            if (image == null) {
                return Optional.empty();
            }
            var plain = plain(image);
            long wanted = Files.size(picture) - WORTH_BYTES;
            return Stream.of(WebpWriter.lossless(plain), WebpWriter.lossyWithLetters(plain, QUALITY))
                    .flatMap(Optional::stream).filter(file -> file.length <= wanted)
                    .min(Comparator.comparingInt(file -> file.length));
        } catch (IOException | RuntimeException e) {
            log.warn("Could not make a smaller file of an image: {}", e.toString());
            return Optional.empty();
        }
    }

    private static Optional<ImageType> type(Path picture) throws IOException {
        try (var in = Files.newInputStream(picture)) {
            return ImageType.of(in.readNBytes(ImageType.HEAD_LENGTH));
        }
    }

    /** Its colours as a browser shows them (sRGB), whatever the file kept them in (grey, a palette, another colour space). */
    private static BufferedImage plain(BufferedImage image) {
        var plain = new BufferedImage(image.getWidth(), image.getHeight(),
                image.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        var graphics = plain.createGraphics();
        try {
            graphics.drawImage(image, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return plain;
    }
}
