package com.javaboard.service.storage;

import com.javaboard.domain.common.ImageType;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.awt.image.BufferedImage;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UploadedPictureTest {

    @Test
    void aWidePictureIsCentredOnASquareCanvas() {
        var wide = new BufferedImage(300, 150, BufferedImage.TYPE_INT_RGB);
        var square = UploadedPicture.fit(wide, 192, 192, 192, 192);
        assertThat(square.getWidth()).isEqualTo(192);
        assertThat(square.getHeight()).isEqualTo(192);
        // Above and below the picture stays transparent.
        assertThat(square.getRGB(96, 0) >>> 24).isZero();
        assertThat(square.getRGB(96, 96) >>> 24).isEqualTo(0xFF);
    }

    @Test
    void aZeroCanvasSideTakesThePictureSide() {
        var band = UploadedPicture.fit(new BufferedImage(100, 20, BufferedImage.TYPE_INT_RGB), 160, 40, 0, 40);
        assertThat(band.getWidth()).isEqualTo(160);
        assertThat(band.getHeight()).isEqualTo(40);
    }

    /** Thin stripes drawn much smaller turn into their mean, not into the few pixels that were looked at. */
    @Test
    void aMuchSmallerPictureStaysSmooth() {
        var stripes = new BufferedImage(1600, 1600, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 1600; x += 2) {
            for (int y = 0; y < 1600; y++) {
                stripes.setRGB(x, y, 0xFFFFFF);
            }
        }
        var small = UploadedPicture.fit(stripes, 40, 40, 0, 40);
        assertThat(small.getRGB(20, 20) & 0xFF).isBetween(110, 145);
    }

    @Test
    void tooLargePicturesAreRefusedBeforeDecoding() throws Exception {
        // A PNG of 20,000 x 20,000 pixels in a few bytes: only its header is looked at.
        var header = java.nio.ByteBuffer.allocate(17).put("IHDR".getBytes()).putInt(20_000).putInt(20_000)
                .put(new byte[] {8, 2, 0, 0, 0}).array();
        var crc = new java.util.zip.CRC32();
        crc.update(header);
        var file = java.nio.ByteBuffer.allocate(33).put(new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}).putInt(13)
                .put(header).putInt((int) crc.getValue()).array();
        assertThatThrownBy(() -> UploadedPicture.read(new MockMultipartFile("file", file), "아이콘", 1_000, Set.of(ImageType.PNG), 160, 40))
                .hasMessageContaining("너무 큽니다");
        assertThatThrownBy(() -> UploadedPicture.read(new MockMultipartFile("file", new byte[1025]), "아이콘", 1_024, Set.of(ImageType.PNG), 160, 40))
                .hasMessageContaining("아이콘 파일은 1KB 이하여야 합니다.");
    }
}
