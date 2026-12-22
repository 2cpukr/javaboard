package com.javaboard.service.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** A large picture is decoded smaller for a small copy, never smaller than twice the copy's width. */
class ImageReadersTest {

    @Test
    void decodesALargePictureAtAboutTwiceTheWidth(@TempDir Path directory) throws Exception {
        var path = directory.resolve("large.jpg");
        ImageIO.write(new BufferedImage(2000, 1000, BufferedImage.TYPE_INT_RGB), "jpg", path.toFile());

        var image = ImageReaders.readScaled(path, 200).orElseThrow();
        assertThat(image.getWidth()).isBetween(400, 799);
        assertThat(image.getHeight()).isBetween(200, 399);
        // Narrower than twice the width: decoded whole.
        assertThat(ImageReaders.readScaled(path, 1500).orElseThrow().getWidth()).isEqualTo(2000);
    }

    @Test
    void nothingForAFileThatIsNoPicture(@TempDir Path directory) throws Exception {
        var path = Files.writeString(directory.resolve("text"), "not a picture");
        assertThat(ImageReaders.readScaled(path, 200)).isEmpty();
    }

    @Test
    void aPictureThatWouldFillTheMemoryIsNotDecoded(@TempDir Path directory) throws Exception {
        // Only the sizes in the headers are large: nothing of such a picture may be decoded.
        assertThat(ImageReaders.readScaled(claiming(directory, true, 8000, 8000), 400)).as("read whole").isEmpty();
        assertThat(ImageReaders.readScaled(claiming(directory, false, 700, 65_000), 400)).as("not made smaller").isEmpty();
        // The same sizes are fine for a camera's JPEG, read a few rows at a time.
        assertThat(ImageReaders.readScaled(claiming(directory, false, 8000, 8000), 400).orElseThrow().getWidth())
                .isEqualTo(800);
    }

    @Test
    void progressiveJpegsOfUsualSizesAreDecoded(@TempDir Path directory) throws Exception {
        var path = jpeg(directory, true, 2000, 1000);
        assertThat(JpegScans.readWhole(path)).isTrue();
        assertThat(ImageReaders.readScaled(path, 200).orElseThrow().getWidth()).isBetween(400, 799);
        assertThat(JpegScans.readWhole(jpeg(directory, false, 2000, 1000))).isFalse();
        assertThat(JpegScans.readWhole(Files.write(directory.resolve("cut"), new byte[] {(byte) 0xFF, (byte) 0xD8, 1})))
                .as("breaks off before its first scan").isTrue();
        assertThat(JpegScans.readWhole(Files.writeString(directory.resolve("text"), "not a picture"))).isFalse();
    }

    private static Path jpeg(Path directory, boolean progressive, int width, int height) throws Exception {
        var path = directory.resolve(width + "x" + height + progressive + ".jpg");
        var writer = ImageIO.getImageWritersByFormatName("jpg").next();
        try (var out = ImageIO.createImageOutputStream(path.toFile())) {
            var param = writer.getDefaultWriteParam();
            param.setProgressiveMode(progressive ? ImageWriteParam.MODE_DEFAULT : ImageWriteParam.MODE_DISABLED);
            writer.setOutput(out);
            writer.write(null, new IIOImage(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), null, null), param);
        } finally {
            writer.dispose();
        }
        return path;
    }

    /** A small JPEG whose frame header says it is {@code width}×{@code height}. */
    private static Path claiming(Path directory, boolean progressive, int width, int height) throws Exception {
        var path = jpeg(directory, progressive, 16, 16);
        var bytes = Files.readAllBytes(path);
        int frame = 2;
        while ((bytes[frame + 1] & 0xFF) != (progressive ? 0xC2 : 0xC0)) {
            frame += 2 + ((bytes[frame + 2] & 0xFF) << 8 | bytes[frame + 3] & 0xFF);
        }
        ByteBuffer.wrap(bytes).putShort(frame + 5, (short) height).putShort(frame + 7, (short) width);
        return Files.write(directory.resolve("claiming" + progressive + width), bytes);
    }
}
