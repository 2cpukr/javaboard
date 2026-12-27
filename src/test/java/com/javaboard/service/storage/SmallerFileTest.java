package com.javaboard.service.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/** What is shown in place of an uploaded banner looks like it; a picture that would not is left alone. */
class SmallerFileTest {

    /** How far one colour of a pixel may be off, of 255. */
    private static final int UNSEEN = 24;

    @TempDir
    private Path folder;

    @Test
    void aBusyPictureGetsMuchSmallerAndLooksTheSame() throws Exception {
        for (var type : new String[] {"png", "jpg"}) {
            var picture = picture(BufferedImage.TYPE_INT_RGB);
            var file = write(encoded(picture, type));
            var smaller = SmallerFile.of(file).orElseThrow();
            assertThat(smaller.length).as(type).isLessThan((int) Files.size(file) * 3 / 4);
            assertSameLook(ImageIO.read(new ByteArrayInputStream(smaller)), picture);
        }
    }

    @Test
    void whatIsSeenThroughStaysSo() throws Exception {
        var smaller = ImageIO.read(new ByteArrayInputStream(SmallerFile.of(write(encoded(picture(BufferedImage.TYPE_INT_ARGB), "png"))).orElseThrow()));
        assertThat(new Color(smaller.getRGB(2, 2), true).getAlpha()).isZero();
        assertThat(new Color(smaller.getRGB(200, 60), true).getAlpha()).isEqualTo(255);
    }

    @Test
    void aFlatDrawingIsKeptToThePixel() throws Exception {
        var drawing = new BufferedImage(1200, 400, BufferedImage.TYPE_INT_RGB);
        var graphics = drawing.createGraphics();
        for (int i = 0; i < 300; i++) {
            graphics.setColor(i % 2 == 0 ? Color.RED : Color.WHITE);
            graphics.fillRect(i * 7 % 1200, i * 13 % 400, 40, 9);
        }
        graphics.dispose();
        var smaller = ImageIO.read(new ByteArrayInputStream(SmallerFile.of(write(encoded(drawing, "png"))).orElseThrow()));
        for (int x = 0; x < 1200; x += 3) {
            for (int y = 0; y < 400; y += 3) {
                assertThat(smaller.getRGB(x, y)).isEqualTo(drawing.getRGB(x, y));
            }
        }
    }

    @Test
    void onesThatWouldLookDifferentOrGainLittleAreLeftAlone() throws Exception {
        var png = encoded(picture(BufferedImage.TYPE_INT_RGB), "png");
        assertThat(SmallerFile.of(write(withChunk(png, "acTL", new byte[8])))).as("moves").isEmpty();
        assertThat(SmallerFile.of(write(withChunk(png, "iCCP", profile(ColorSpace.CS_LINEAR_RGB))))).as("other colours").isEmpty();
        assertThat(SmallerFile.of(write(withChunk(png, "iCCP", profile(ColorSpace.CS_sRGB))))).as("the usual colours").isPresent();
        assertThat(SmallerFile.of(write(encoded(picture(BufferedImage.TYPE_INT_RGB), "gif")))).as("a GIF may move").isEmpty();
        assertThat(SmallerFile.of(write(encoded(new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB), "png")))).as("small already").isEmpty();
        assertThat(SmallerFile.of(write(Arrays.copyOf(png, png.length / 2)))).as("cut short").isEmpty();
        assertThat(SmallerFile.of(write(new byte[] {1, 2, 3}))).as("no picture").isEmpty();
        assertThat(SmallerFile.of(folder.resolve("none"))).isEmpty();
    }

    private Path write(byte[] content) throws Exception {
        return Files.write(Files.createTempFile(folder, "picture", null), content);
    }

    /** A soft picture with letters and a little noise, as a photo has; see-through around it when it can be. */
    private static BufferedImage picture(int type) {
        var picture = new BufferedImage(400, 120, type);
        var graphics = picture.createGraphics();
        graphics.setPaint(new GradientPaint(0, 0, new Color(20, 90, 200), 400, 120, new Color(240, 200, 60)));
        graphics.fillRect(10, 10, 380, 100);
        graphics.dispose();
        var random = new Random(7);
        for (int x = 10; x < 390; x++) {
            for (int y = 10; y < 110; y++) {
                var colour = new Color(picture.getRGB(x, y));
                int light = random.nextInt(7) - 3;
                picture.setRGB(x, y, new Color(shifted(colour.getRed(), light), shifted(colour.getGreen(), light), shifted(colour.getBlue(), light)).getRGB());
            }
        }
        return picture;
    }

    private static int shifted(int colour, int by) {
        return Math.clamp(colour + by, 0, 255);
    }

    private static void assertSameLook(BufferedImage shown, BufferedImage uploaded) {
        assertThat(shown.getWidth()).isEqualTo(uploaded.getWidth());
        assertThat(shown.getHeight()).isEqualTo(uploaded.getHeight());
        for (int x = 20; x < 380; x += 5) {
            for (int y = 20; y < 100; y += 5) {
                var one = new Color(shown.getRGB(x, y));
                var other = new Color(uploaded.getRGB(x, y));
                assertThat(Math.abs(one.getRed() - other.getRed())).isLessThan(UNSEEN);
                assertThat(Math.abs(one.getGreen() - other.getGreen())).isLessThan(UNSEEN);
                assertThat(Math.abs(one.getBlue() - other.getBlue())).isLessThan(UNSEEN);
            }
        }
    }

    private static byte[] encoded(BufferedImage picture, String type) throws Exception {
        var bytes = new ByteArrayOutputStream();
        assertThat(ImageIO.write(picture, type, bytes)).isTrue();
        return bytes.toByteArray();
    }

    /** The content of an iCCP chunk: a name, 0, the method and the squeezed profile. */
    private static byte[] profile(int colours) throws Exception {
        var content = new ByteArrayOutputStream();
        content.writeBytes(new byte[] {'x', 0, 0});
        try (var squeezed = new DeflaterOutputStream(content)) {
            squeezed.write(ICC_Profile.getInstance(colours).getData());
        }
        return content.toByteArray();
    }

    /** The PNG with one more chunk after its signature and header. */
    private static byte[] withChunk(byte[] png, String name, byte[] content) {
        var chunk = ByteBuffer.allocate(12 + content.length).putInt(content.length).put(name.getBytes(StandardCharsets.US_ASCII)).put(content);
        var crc = new CRC32();
        crc.update(chunk.array(), 4, 4 + content.length);
        chunk.putInt((int) crc.getValue());
        var with = new ByteArrayOutputStream();
        with.write(png, 0, 33);
        with.writeBytes(chunk.array());
        with.write(png, 33, png.length - 33);
        return with.toByteArray();
    }
}
