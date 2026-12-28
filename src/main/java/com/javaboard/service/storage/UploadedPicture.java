package com.javaboard.service.storage;

import com.javaboard.domain.common.ImageType;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.common.ByteSizes;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * A small picture someone uploads to be redrawn by the site (a nickname icon, the site icon): read only when its
 * content is one of the accepted kinds and it is not too large to decode (checked from its header), then drawn into a
 * new PNG, which also drops whatever the file carried besides the picture (location, comments). Refusals are 400 on
 * field {@code file}, worded with the {@code subject} ("아이콘").
 */
public final class UploadedPicture {

    private static final float JPEG_QUALITY = 0.9f;
    /** Decoded this many times larger than drawn (and {@code readScaled} doubles it), so that a much smaller picture stays smooth. */
    private static final int SPARE = 2;
    /** Pictures decoded at once; more wait up to {@value #WAIT_SECONDS} seconds, so many large ones cannot fill the memory. */
    private static final Semaphore DECODING = new Semaphore(2);
    private static final int WAIT_SECONDS = 10;
    private static final String UNREADABLE = "그림을 읽을 수 없습니다. 다른 그림을 올려 주세요.";
    private static final String TOO_LARGE = "그림의 가로·세로가 너무 큽니다. 더 작은 그림을 올려 주세요.";

    private UploadedPicture() {
    }

    /**
     * The picture, upright, decoded only as large as {@link #fit} into {@code boxWidth}×{@code boxHeight} needs (a phone's
     * photo takes little memory, {@link ImageReaders#readScaled}), or a 400 that says what was wrong.
     */
    public static BufferedImage read(MultipartFile file, String subject, long maxBytes, Set<ImageType> accepted,
                                     int boxWidth, int boxHeight) {
        if (file == null || file.isEmpty()) {
            throw invalid(subject + " 그림 파일을 고르세요.");
        }
        if (file.getSize() > maxBytes) {
            throw invalid(subject + " 파일은 " + ByteSizes.format(maxBytes) + " 이하여야 합니다.");
        }
        Path copy = null;
        try {
            copy = Files.createTempFile("picture", null);
            file.transferTo(copy);
            var type = typeOf(copy).filter(accepted::contains)
                    .orElseThrow(() -> invalid(names(accepted) + " 그림만 올릴 수 있습니다."));
            var size = ImageDimensions.of(copy).orElseThrow(() -> invalid(UNREADABLE));
            if (!ImageReaders.decodable(type, size.width, size.height)) {
                throw invalid(TOO_LARGE);
            }
            double scale = Math.min((double) boxWidth / size.width, (double) boxHeight / size.height);
            return decode(copy, (int) Math.ceil(size.width * scale * SPARE));
        } catch (BusinessException refused) {
            throw refused;
        } catch (IOException | RuntimeException unreadable) {
            throw invalid(UNREADABLE);
        } finally {
            if (copy != null) {
                LocalFiles.delete(copy);
            }
        }
    }

    private static BufferedImage decode(Path file, int width) throws IOException {
        boolean turn = false;
        try {
            turn = DECODING.tryAcquire(WAIT_SECONDS, TimeUnit.SECONDS);
            if (!turn) {
                throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "file", "지금 올라온 그림이 많습니다. 잠시 뒤 다시 올려 주세요.");
            }
            return ImageReaders.readScaled(file, width).orElseThrow(() -> invalid(TOO_LARGE));
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new IOException(stopped);
        } finally {
            if (turn) {
                DECODING.release();
            }
        }
    }

    private static Optional<ImageType> typeOf(Path file) throws IOException {
        try (var in = Files.newInputStream(file)) {
            return ImageType.of(in.readNBytes(ImageType.HEAD_LENGTH));
        }
    }

    /**
     * The picture scaled to fit {@code boxWidth}×{@code boxHeight} (keeping its shape), centred on a transparent
     * canvas of {@code canvasWidth}×{@code canvasHeight}; a canvas side of 0 takes the scaled picture's side.
     */
    public static BufferedImage fit(BufferedImage picture, int boxWidth, int boxHeight, int canvasWidth, int canvasHeight) {
        var size = fitted(picture.getWidth(), picture.getHeight(), boxWidth, boxHeight);
        int width = size.width;
        int height = size.height;
        int canvasW = canvasWidth > 0 ? canvasWidth : width;
        int canvasH = canvasHeight > 0 ? canvasHeight : height;
        // Halved until it is near its size: drawn much smaller at once, most of its pixels would be left out.
        var near = picture;
        while (near.getWidth() >= width * 2 && near.getHeight() >= height * 2) {
            near = drawn(near, near.getWidth() / 2, near.getHeight() / 2, near.getWidth() / 2, near.getHeight() / 2);
        }
        return drawn(near, width, height, canvasW, canvasH);
    }

    /** The size {@link #fit} draws a picture of this size in. */
    public static Dimension fitted(int width, int height, int boxWidth, int boxHeight) {
        double scale = Math.min((double) boxWidth / width, (double) boxHeight / height);
        return new Dimension(Math.max(1, (int) Math.round(width * scale)), Math.max(1, (int) Math.round(height * scale)));
    }

    private static BufferedImage drawn(BufferedImage picture, int width, int height, int canvasWidth, int canvasHeight) {
        var canvas = new BufferedImage(canvasWidth, canvasHeight, BufferedImage.TYPE_INT_ARGB);
        var graphics = canvas.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(picture, (canvasWidth - width) / 2, (canvasHeight - height) / 2, width, height, null);
        } finally {
            graphics.dispose();
        }
        return canvas;
    }

    /** The picture as PNG bytes. */
    public static byte[] png(BufferedImage picture) {
        try {
            var out = new ByteArrayOutputStream();
            ImageIO.write(picture, "png", out);
            return out.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not write a PNG", exception);
        }
    }

    /** The picture on white as JPEG bytes (quality {@value #JPEG_QUALITY}). */
    public static byte[] jpeg(BufferedImage picture) {
        var flat = new BufferedImage(picture.getWidth(), picture.getHeight(), BufferedImage.TYPE_INT_RGB);
        var graphics = flat.createGraphics();
        try {
            graphics.drawImage(picture, 0, 0, Color.WHITE, null);
        } finally {
            graphics.dispose();
        }
        var writer = ImageIO.getImageWritersByFormatName("jpg").next();
        var out = new ByteArrayOutputStream();
        try (var stream = ImageIO.createImageOutputStream(out)) {
            var options = writer.getDefaultWriteParam();
            options.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            options.setCompressionQuality(JPEG_QUALITY);
            writer.setOutput(stream);
            writer.write(null, new IIOImage(flat, null, null), options);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not write a JPEG", exception);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    private static String names(Set<ImageType> accepted) {
        return accepted.stream().sorted().map(UploadedPicture::label).collect(Collectors.joining(", "));
    }

    private static String label(ImageType type) {
        return switch (type) {
            case WEBP -> "WebP";
            default -> type.name();
        };
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "file", message);
    }
}
