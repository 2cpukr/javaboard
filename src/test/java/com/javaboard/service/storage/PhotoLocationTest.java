package com.javaboard.service.storage;

import com.javaboard.domain.common.ImageType;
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

/** Taking the place a photo was taken out of JPEG, PNG and WebP files, keeping the rest. */
class PhotoLocationTest {

    @Test
    void aJpegLosesItsGpsAndXmpButKeepsItsOrientationAndPicture(@TempDir Path folder) throws Exception {
        var file = folder.resolve("photo");
        Files.write(file, jpegWithGps());

        PhotoLocation.strip(file, ImageType.JPEG);
        var result = Files.readAllBytes(file);

        assertThat(indexOf(result, LATITUDE)).as("the latitude is gone").isEqualTo(-1);
        assertThat(new String(result, StandardCharsets.ISO_8859_1)).doesNotContain("GPSLatitude", "ns.adobe.com");
        int exif = indexOf(result, "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1));
        assertThat(exif).isPositive();
        int tiff = exif + 6;
        assertThat(result[tiff + 10]).as("the orientation tag stays").isEqualTo((byte) 0x01);
        assertThat(result[tiff + 11]).isEqualTo((byte) 0x12);
        assertThat(result[tiff + 38]).as("the GPS directory has no entries").isZero();
        assertThat(result[tiff + 39]).isZero();
        assertThat(ImageIO.read(new ByteArrayInputStream(result)).getWidth()).isEqualTo(8);
    }

    @Test
    void aPngLosesTheGpsOfItsExifChunkWithAFreshChecksum() throws Exception {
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

        var result = PhotoLocation.strip(png.toByteArray(), ImageType.PNG);

        assertThat(indexOf(result, LATITUDE)).isEqualTo(-1);
        int at = indexOf(result, "eXIf".getBytes(StandardCharsets.ISO_8859_1));
        var check = new CRC32();
        check.update(result, at, 4 + data.length);
        assertThat(ByteBuffer.wrap(result, at + 4 + data.length, 4).getInt()).isEqualTo((int) check.getValue());
        assertThat(ImageIO.read(new ByteArrayInputStream(result)).getWidth()).isEqualTo(8);
    }

    @Test
    void aWebpLosesTheGpsOfItsExifAndItsXmpWithTheSizesAndFlagsFixed() {
        var exif = tiff();
        var xmp = "<x:xmpmeta exif:GPSLatitude=\"37,33N\"/>".getBytes(StandardCharsets.UTF_8);
        var body = ByteBuffer.allocate(4 + 18 + 8 + exif.length + 8 + xmp.length + (xmp.length & 1)).order(ByteOrder.LITTLE_ENDIAN);
        body.put("WEBP".getBytes(StandardCharsets.ISO_8859_1));
        body.put("VP8X".getBytes(StandardCharsets.ISO_8859_1)).putInt(10).put((byte) 0x0C).put(new byte[9]);
        body.put("EXIF".getBytes(StandardCharsets.ISO_8859_1)).putInt(exif.length).put(exif);
        body.put("XMP ".getBytes(StandardCharsets.ISO_8859_1)).putInt(xmp.length).put(xmp);
        var webp = ByteBuffer.allocate(8 + body.capacity()).order(ByteOrder.LITTLE_ENDIAN);
        webp.put("RIFF".getBytes(StandardCharsets.ISO_8859_1)).putInt(body.capacity()).put(body.array());

        var result = PhotoLocation.strip(webp.array(), ImageType.WEBP);

        assertThat(indexOf(result, LATITUDE)).isEqualTo(-1);
        assertThat(new String(result, StandardCharsets.ISO_8859_1)).doesNotContain("XMP ", "GPSLatitude");
        assertThat(ByteBuffer.wrap(result, 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt()).isEqualTo(result.length - 8);
        assertThat(result[20]).as("the XMP flag is cleared, EXIF stays").isEqualTo((byte) 0x08);
    }

    @Test
    void aPictureWithoutAPlaceIsLeftAsItIs() throws Exception {
        var plain = encoded("jpg");
        assertThat(PhotoLocation.strip(plain, ImageType.JPEG)).isSameAs(plain);
        var png = encoded("png");
        assertThat(PhotoLocation.strip(png, ImageType.PNG)).isSameAs(png);
        var broken = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0x7F, 0x7F};
        assertThat(PhotoLocation.strip(broken, ImageType.JPEG)).isSameAs(broken);
    }
}
