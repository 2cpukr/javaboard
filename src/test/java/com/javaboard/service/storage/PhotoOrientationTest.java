package com.javaboard.service.storage;

import com.javaboard.domain.common.ImageType;
import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.support.GpsPhotos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.zip.CRC32;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A phone's photo says how it is to be turned; what the site draws of it stands the same way. The test photo is
 * 1200×600 with its top left quarter red, the rest blue.
 */
class PhotoOrientationTest {

    private static final int WIDTH = 1200;
    private static final int HEIGHT = 600;

    /** Where the red quarter is seen for each orientation (EXIF: which side the stored top left ends up on). */
    @ParameterizedTest
    @CsvSource({"1,left,top", "2,right,top", "3,right,bottom", "4,left,bottom",
            "5,left,top", "6,right,top", "7,right,bottom", "8,left,bottom"})
    void theSmallerCopiesStandAsThePhotoIsShown(int orientation, String side, String end, @TempDir Path directory) throws Exception {
        var store = new AttachmentStore(directory);
        var file = store.store(new MockMultipartFile("file", "photo.jpg", "image/jpeg", jpeg(orientation)), "photo.jpg");
        boolean sideways = orientation >= 5;
        assertThat(file.width()).as("shown width").isEqualTo(sideways ? HEIGHT : WIDTH);
        assertThat(file.height()).isEqualTo(sideways ? WIDTH : HEIGHT);

        var copies = store.makeCopies(file, 500).orElseThrow();
        for (var path : new Path[] {store.find(copies.thumbnailName()).orElseThrow(), store.findSmall(file.storedName(), null).orElseThrow()}) {
            var copy = ImageIO.read(path.toFile());
            assertThat((double) copy.getHeight() / copy.getWidth()).isEqualTo(sideways ? 2 : 0.5);
            assertRedAt(copy, side, end);
        }
    }

    @Test
    void anIconDrawnFromAPhonePhotoStands() throws Exception {
        var icon = UploadedPicture.read(new MockMultipartFile("file", "a.jpg", "image/jpeg", jpeg(6)), "아이콘", 1_000_000,
                Set.of(ImageType.JPEG), 4000, 4000);
        assertThat(new Dimension(icon.getWidth(), icon.getHeight())).isEqualTo(new Dimension(HEIGHT, WIDTH));
        assertRedAt(icon, "right", "top");
    }

    @Test
    void aPngSaysItInItsOwnChunkAndAWebpIsShownAsStored(@TempDir Path directory) throws Exception {
        var plain = encoded("png");
        var chunk = ByteBuffer.allocate(12 + tiff(6).length).putInt(tiff(6).length).put("eXIf".getBytes(StandardCharsets.US_ASCII)).put(tiff(6));
        var crc = new CRC32();
        crc.update(chunk.array(), 4, 4 + tiff(6).length);
        chunk.putInt((int) crc.getValue());
        var png = new ByteArrayOutputStream();
        png.write(plain, 0, 33); // the signature and IHDR
        png.writeBytes(chunk.array());
        png.write(plain, 33, plain.length - 33);
        assertThat(ImageDimensions.of(Files.write(directory.resolve("png"), png.toByteArray()))).contains(new Dimension(HEIGHT, WIDTH));

        var webp = new ByteArrayOutputStream();
        webp.writeBytes(encoded("webp"));
        webp.writeBytes("EXIF".getBytes(StandardCharsets.US_ASCII));
        webp.writeBytes(new byte[] {(byte) tiff(6).length, 0, 0, 0});
        webp.writeBytes(tiff(6));
        assertThat(ImageDimensions.of(Files.write(directory.resolve("webp"), webp.toByteArray()))).contains(new Dimension(WIDTH, HEIGHT));
    }

    @Test
    void aBrokenOrMissingOrientationIsUpright(@TempDir Path directory) throws Exception {
        assertThat(PhotoOrientation.of(Files.write(directory.resolve("plain"), encoded("jpg")))).isEqualTo(PhotoOrientation.UPRIGHT);
        assertThat(PhotoOrientation.of(Files.write(directory.resolve("cut"), new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0, 90,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0}))).isEqualTo(PhotoOrientation.UPRIGHT);
        assertThat(PhotoOrientation.of(directory.resolve("gone"))).isEqualTo(PhotoOrientation.UPRIGHT);
    }

    private static void assertRedAt(BufferedImage picture, String side, String end) {
        for (int column = 0; column < 2; column++) {
            for (int row = 0; row < 2; row++) {
                var color = new Color(picture.getRGB(picture.getWidth() * (1 + 2 * column) / 4, picture.getHeight() * (1 + 2 * row) / 4));
                boolean red = side.equals(column == 0 ? "left" : "right") && end.equals(row == 0 ? "top" : "bottom");
                assertThat(color.getRed() > color.getBlue()).as("column " + column + ", row " + row).isEqualTo(red);
            }
        }
    }

    private static byte[] encoded(String format) throws Exception {
        var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < WIDTH; x++) {
            for (int y = 0; y < HEIGHT; y++) {
                image.setRGB(x, y, x < WIDTH / 2 && y < HEIGHT / 2 ? 0xFF0000 : 0x0000FF);
            }
        }
        var out = new ByteArrayOutputStream();
        assertThat(ImageIO.write(image, format, out)).isTrue();
        return out.toByteArray();
    }

    private static byte[] tiff(int orientation) {
        return new byte[] {'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1, 1, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0, 0, 0, 0, 0};
    }

    private static byte[] jpeg(int orientation) throws Exception {
        var plain = encoded("jpg");
        var jpeg = new ByteArrayOutputStream();
        jpeg.write(plain, 0, 2);
        jpeg.writeBytes(GpsPhotos.segment(0xE1, "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1), tiff(orientation)));
        jpeg.write(plain, 2, plain.length - 2);
        return jpeg.toByteArray();
    }
}
