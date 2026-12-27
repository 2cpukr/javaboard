package com.javaboard.service.storage;

import com.luciad.imageio.webp.CompressionType;
import com.luciad.imageio.webp.WebPWriteParam;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Writes the copies of pictures as WebP (transparency kept). The writer is a native library; where it cannot run,
 * nothing is written from then on and the caller keeps or makes another format.
 */
public final class WebpWriter {

    private static final Logger log = LoggerFactory.getLogger(WebpWriter.class);

    /** Whether the writer failed to load on this server. */
    private static volatile boolean broken;

    private WebpWriter() {
    }

    /** A lossy copy ({@code quality} 0 to 1), for photos shown small. */
    public static Optional<byte[]> lossy(BufferedImage image, float quality) throws IOException {
        return write(image, param -> {
            param.setCompressionType(CompressionType.Lossy);
            param.setCompressionQuality(quality);
        });
    }

    /** A lossy copy that keeps the edges of coloured letters, which an ordinary one blurs (it holds colours at half size). */
    public static Optional<byte[]> lossyWithLetters(BufferedImage image, float quality) throws IOException {
        return write(image, param -> {
            param.setCompressionType(CompressionType.Lossy);
            param.setCompressionQuality(quality);
            param.setUseSharpYUV(true);
        });
    }

    /** A copy that is the same to the pixel; the smaller one for flat drawings. */
    public static Optional<byte[]> lossless(BufferedImage image) throws IOException {
        return write(image, param -> param.setCompressionType(CompressionType.Lossless));
    }

    private static Optional<byte[]> write(BufferedImage image, Consumer<WebPWriteParam> options) throws IOException {
        var writers = ImageIO.getImageWritersByFormatName("webp");
        if (broken || !writers.hasNext()) {
            return Optional.empty();
        }
        var writer = writers.next();
        var bytes = new ByteArrayOutputStream();
        try (var out = ImageIO.createImageOutputStream(bytes)) {
            var param = (WebPWriteParam) writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            options.accept(param);
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (LinkageError e) {
            log.warn("The WebP writer cannot run on this server; pictures keep their own format, smaller copies are JPEG or PNG: {}", e.toString());
            broken = true;
            return Optional.empty();
        } finally {
            writer.dispose();
        }
        // After the stream is closed, which writes what it still held.
        return Optional.of(bytes.toByteArray());
    }
}
