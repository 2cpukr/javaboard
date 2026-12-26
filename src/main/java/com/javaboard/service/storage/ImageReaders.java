package com.javaboard.service.storage;

import com.javaboard.domain.common.ImageType;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Reads stored pictures with an {@link ImageReader}  (sizes from the header, smaller decoding for copies).
 * A picture that would keep more than {@value #MAX_HELD_PIXELS} pixels in memory is not decoded: what the header
 * claims, not the file's size, decides how much memory decoding takes.
 */
public final class ImageReaders {

    /** The most pixels kept in memory while decoding one picture. */
    static final long MAX_HELD_PIXELS = 40_000_000L;

    /** The most pixels of a picture gone through, so that a tiny file cannot make the server work on an enormous one. */
    public static final long MAX_PIXELS = 250_000_000L;
    /** The most pixels of a WebP, which is decoded whole. */
    public static final long MAX_WEBP_PIXELS = 16_000_000L;

    /** What to read with an open reader. */
    @FunctionalInterface
    public interface ReaderWork<T> {
        T read(ImageReader reader) throws IOException;
    }

    private ImageReaders() {
    }

    /** Whether a picture of this type and size may be decoded for a smaller copy. */
    public static boolean decodable(ImageType type, int width, int height) {
        return (long) width * height <= (type == ImageType.WEBP ? MAX_WEBP_PIXELS : MAX_PIXELS);
    }

    /** Runs {@code work} with a reader for the picture; empty when no reader knows its format. */
    public static <T> Optional<T> withReader(Path path, ReaderWork<T> work) throws IOException {
        try (var input = ImageIO.createImageInputStream(path.toFile())) {
            var readers = input == null ? null : ImageIO.getImageReaders(input);
            if (readers == null || !readers.hasNext()) {
                return Optional.empty();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                return Optional.ofNullable(work.read(reader));
            } finally {
                reader.dispose();
            }
        }
    }

    /**
     * Decodes the picture, upright ({@link PhotoOrientation}), at about twice {@code width} or more, skipping rows and columns while reading (subsampling),
     * so a large photo is never decoded whole to make a small copy; empty when it cannot be read or would keep more than
     * {@value #MAX_HELD_PIXELS} pixels in memory: the smaller picture, or all of it for a JPEG that is only read whole
     * ({@link JpegScans#readWhole}).
     */
    public static Optional<BufferedImage> readScaled(Path path, int width) throws IOException {
        boolean whole = JpegScans.readWhole(path);
        var orientation = PhotoOrientation.of(path);
        return withReader(path, reader -> {
            int step = Math.max(1, (orientation.sideways() ? reader.getHeight(0) : reader.getWidth(0)) / (Math.max(1, width) * 2));
            int kept = whole ? 1 : step;
            if ((long) (reader.getWidth(0) / kept) * (reader.getHeight(0) / kept) > MAX_HELD_PIXELS) {
                return null;
            }
            var param = reader.getDefaultReadParam();
            param.setSourceSubsampling(step, step, 0, 0);
            return orientation.upright(reader.read(0, param));
        });
    }
}
