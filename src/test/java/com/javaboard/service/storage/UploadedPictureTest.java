package com.javaboard.service.storage;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.assertj.core.api.Assertions.assertThat;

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
}
