package com.javaboard.service.storage;

import com.javaboard.domain.common.ImageType;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A small picture someone uploads to be redrawn by the site (a nickname icon, the site icon): read only when its
 * content is one of the accepted kinds and its sides are not too long (checked before decoding), then drawn into a
 * new PNG, which also drops whatever the file carried besides the picture (location, comments). Refusals are 400 on
 * field {@code file}, worded with the {@code subject} ("아이콘").
 */
public final class UploadedPicture {

    private static final float JPEG_QUALITY = 0.9f;

    private UploadedPicture() {
    }

    /** The decoded picture, upright, or a 400 that says what was wrong. */
    public static BufferedImage read(MultipartFile file, String subject, long maxBytes, Set<ImageType> accepted,
                                     int maxSide) {
        if (file == null || file.isEmpty()) {
            throw invalid(subject + " 그림 파일을 고르세요.");
        }
        if (file.getSize() > maxBytes) {
            throw invalid(subject + " 파일은 " + maxBytes / 1024 + "KB 이하여야 합니다.");
        }
        try {
            byte[] bytes = file.getBytes();
            var kind = ImageType.of(bytes).filter(accepted::contains)
                    .orElseThrow(() -> invalid(names(accepted) + " 그림만 올릴 수 있습니다."));
            try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
                var readers = input == null ? null : ImageIO.getImageReaders(input);
                if (readers == null || !readers.hasNext()) {
                    throw invalid("그림을 읽을 수 없습니다.");
                }
                var reader = readers.next();
                try {
                    reader.setInput(input, true, true);
                    if (reader.getWidth(0) > maxSide || reader.getHeight(0) > maxSide) {
                        throw invalid("그림이 너무 큽니다. 가로·세로 " + maxSide + "px 이하로 올리세요.");
                    }
                    return orientation(bytes).upright(reader.read(0));
                } finally {
                    reader.dispose();
                }
            } catch (IOException | RuntimeException exception) {
                if (exception instanceof BusinessException business) {
                    throw business;
                }
                throw invalid(kind.name() + " 그림을 읽을 수 없습니다.");
            }
        } catch (IOException exception) {
            throw invalid("그림을 읽을 수 없습니다.");
        }
    }

    private static PhotoOrientation orientation(byte[] bytes) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            return PhotoOrientation.of(input);
        }
    }

    /**
     * The picture scaled to fit {@code boxWidth}×{@code boxHeight} (keeping its shape), centred on a transparent
     * canvas of {@code canvasWidth}×{@code canvasHeight}; a canvas side of 0 takes the scaled picture's side.
     */
    public static BufferedImage fit(BufferedImage picture, int boxWidth, int boxHeight, int canvasWidth, int canvasHeight) {
        double scale = Math.min((double) boxWidth / picture.getWidth(), (double) boxHeight / picture.getHeight());
        int width = Math.max(1, (int) Math.round(picture.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(picture.getHeight() * scale));
        int canvasW = canvasWidth > 0 ? canvasWidth : width;
        int canvasH = canvasHeight > 0 ? canvasHeight : height;
        var canvas = new BufferedImage(canvasW, canvasH, BufferedImage.TYPE_INT_ARGB);
        var graphics = canvas.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(picture, (canvasW - width) / 2, (canvasH - height) / 2, width, height, null);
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
