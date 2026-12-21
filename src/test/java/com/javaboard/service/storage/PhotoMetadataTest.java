package com.javaboard.service.storage;

import com.javaboard.domain.common.ImageType;
import com.javaboard.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static com.javaboard.support.GpsPhotos.*;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Leaving only the orientation in JPEG, PNG and WebP files (no place, camera, owner, text or extra pictures). */
class PhotoMetadataTest {

    @Test
    void aJpegKeepsOnlyItsOrientationAndPicture(@TempDir Path folder) throws Exception {
        var file = folder.resolve("photo");
        var plain = encoded("jpg");
        var jpeg = new ByteArrayOutputStream();
        jpeg.writeBytes(jpegWithGps());
        jpeg.writeBytes("appended picture Exif\0\0 owner".getBytes(StandardCharsets.ISO_8859_1));
        var withExtras = new ByteArrayOutputStream();
        withExtras.write(jpeg.toByteArray(), 0, 2);
        withExtras.writeBytes(segment(0xFE, "camera owner Kim".getBytes(StandardCharsets.UTF_8)));
        withExtras.writeBytes(segment(0xED, "Photoshop 3.0\0 by-line".getBytes(StandardCharsets.ISO_8859_1)));
        withExtras.writeBytes(segment(0xE2, "MPF\0 second picture".getBytes(StandardCharsets.ISO_8859_1)));
        withExtras.write(jpeg.toByteArray(), 2, jpeg.size() - 2);
        Files.write(file, withExtras.toByteArray());

        PhotoMetadata.strip(file, ImageType.JPEG);
        var result = Files.readAllBytes(file);

        assertThat(indexOf(result, LATITUDE)).as("the latitude is gone").isEqualTo(-1);
        assertThat(new String(result, StandardCharsets.ISO_8859_1))
                .doesNotContain("GPSLatitude", "ns.adobe.com", "owner", "by-line", "MPF", "appended");
        int exif = indexOf(result, "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1));
        assertThat(exif).isPositive();
        int tiff = exif + 6;
        assertThat(result[tiff + 9]).as("one entry").isEqualTo((byte) 1);
        assertThat(result[tiff + 10]).as("the orientation tag stays").isEqualTo((byte) 0x01);
        assertThat(result[tiff + 11]).isEqualTo((byte) 0x12);
        assertThat(result[tiff + 19]).as("rotated, as before").isEqualTo((byte) 6);
        assertThat(result.length - plain.length).as("only the small EXIF was added").isEqualTo(2 + 2 + 6 + 26);
        assertThat(ImageIO.read(new ByteArrayInputStream(result)).getWidth()).isEqualTo(8);
    }

    @Test
    void anUprightPhotoLosesItsWholeExif() {
        var tiff = tiff();
        tiff[19] = 1;
        var plain = new byte[0];
        try {
            plain = encoded("jpg");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        var jpeg = new ByteArrayOutputStream();
        jpeg.write(plain, 0, 2);
        jpeg.writeBytes(segment(0xE1, "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1), tiff));
        jpeg.write(plain, 2, plain.length - 2);
        assertThat(PhotoMetadata.strip(jpeg.toByteArray(), ImageType.JPEG)).isEqualTo(plain);
    }

    @Test
    void aFileWhoseStructureCannotBeFollowedIsRefused(@TempDir Path folder) throws Exception {
        var broken = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0x7F, 0x7F};
        var file = folder.resolve("broken");
        Files.write(file, broken);
        assertThatThrownBy(() -> PhotoMetadata.strip(file, ImageType.JPEG)).isInstanceOf(BusinessException.class)
                .hasMessage(PhotoMetadata.UNREADABLE);
        var png = encoded("png");
        assertThatThrownBy(() -> PhotoMetadata.strip(java.util.Arrays.copyOf(png, png.length - 5), ImageType.PNG))
                .isInstanceOf(PhotoMetadata.Unreadable.class);
    }

    @Test
    void aPngKeepsAnExifChunkWithTheOrientationOnlyAndAFreshChecksum() throws Exception {
        var plain = encoded("png");
        var data = tiff();
        var chunk = ByteBuffer.allocate(12 + data.length);
        chunk.putInt(data.length).put("eXIf".getBytes(StandardCharsets.ISO_8859_1)).put(data);
        var crc = new CRC32();
        crc.update(chunk.array(), 4, 4 + data.length);
        chunk.putInt((int) crc.getValue());
        var png = new ByteArrayOutputStream();
        png.write(plain, 0, 33);
        png.writeBytes(chunk.array());
        png.write(plain, 33, plain.length - 33);

        var result = PhotoMetadata.strip(png.toByteArray(), ImageType.PNG);

        assertThat(indexOf(result, LATITUDE)).isEqualTo(-1);
        int at = indexOf(result, "eXIf".getBytes(StandardCharsets.ISO_8859_1));
        assertThat(ByteBuffer.wrap(result, at - 4, 4).getInt()).as("orientation only").isEqualTo(26);
        var check = new CRC32();
        check.update(result, at, 4 + 26);
        assertThat(ByteBuffer.wrap(result, at + 4 + 26, 4).getInt()).isEqualTo((int) check.getValue());
        assertThat(ImageIO.read(new ByteArrayInputStream(result)).getWidth()).isEqualTo(8);
    }

    @Test
    void aWebpKeepsItsOrientationAndLosesItsXmpWithTheSizesAndFlagsFixed() {
        var exif = tiff();
        var xmp = "<x:xmpmeta exif:GPSLatitude=\"37,33N\"/>".getBytes(StandardCharsets.UTF_8);
        var body = ByteBuffer.allocate(4 + 18 + 8 + exif.length + 8 + xmp.length + (xmp.length & 1)).order(ByteOrder.LITTLE_ENDIAN);
        body.put("WEBP".getBytes(StandardCharsets.ISO_8859_1));
        body.put("VP8X".getBytes(StandardCharsets.ISO_8859_1)).putInt(10).put((byte) 0x0C).put(new byte[9]);
        body.put("EXIF".getBytes(StandardCharsets.ISO_8859_1)).putInt(exif.length).put(exif);
        body.put("XMP ".getBytes(StandardCharsets.ISO_8859_1)).putInt(xmp.length).put(xmp);
        var webp = ByteBuffer.allocate(8 + body.capacity()).order(ByteOrder.LITTLE_ENDIAN);
        webp.put("RIFF".getBytes(StandardCharsets.ISO_8859_1)).putInt(body.capacity()).put(body.array());

        var result = PhotoMetadata.strip(webp.array(), ImageType.WEBP);

        assertThat(indexOf(result, LATITUDE)).isEqualTo(-1);
        assertThat(new String(result, StandardCharsets.ISO_8859_1)).doesNotContain("XMP ", "GPSLatitude");
        assertThat(ByteBuffer.wrap(result, 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt()).isEqualTo(result.length - 8);
        assertThat(result[20]).as("the XMP flag is cleared, EXIF stays").isEqualTo((byte) 0x08);
    }

    @Test
    void aPictureWithNothingToRemoveIsLeftAsItIs() throws Exception {
        var plain = encoded("jpg");
        assertThat(PhotoMetadata.strip(plain, ImageType.JPEG)).isSameAs(plain);
        var png = encoded("png");
        assertThat(PhotoMetadata.strip(png, ImageType.PNG)).isSameAs(png);
    }

    @Test
    void aGifLosesWhatIsHiddenAfterItsEnd(@TempDir Path folder) throws Exception {
        var gif = encoded("gif");
        assertThat(PhotoMetadata.strip(gif, ImageType.GIF)).isSameAs(gif);
        var hidden = "<?php system($_GET['c']); ?>MZ".getBytes(StandardCharsets.ISO_8859_1);
        var smuggled = ByteBuffer.allocate(gif.length + hidden.length).put(gif).put(hidden).array();
        var file = folder.resolve("hidden.gif");
        Files.write(file, smuggled);
        PhotoMetadata.strip(file, ImageType.GIF);
        assertThat(Files.readAllBytes(file)).isEqualTo(gif);
        assertThat(ImageIO.read(file.toFile())).isNotNull();

        var cut = folder.resolve("cut.gif");
        Files.write(cut, java.util.Arrays.copyOf(gif, gif.length - 4));
        assertThatThrownBy(() -> PhotoMetadata.strip(cut, ImageType.GIF)).isInstanceOf(BusinessException.class);
    }
}
