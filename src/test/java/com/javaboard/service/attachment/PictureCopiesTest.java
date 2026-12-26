package com.javaboard.service.attachment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.Random;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

class PictureCopiesTest {

    /** Someone who opens a picture while its copies are being written gets the picture as uploaded, never a half-written copy. */
    @Test
    void aPictureIsThereAllTheWhileItsCopiesAreMade(@TempDir Path directory) throws Exception {
        var store = new AttachmentStore(directory);
        for (int round = 0; round < 5; round++) {
            var file = store.store(new MockMultipartFile("file", "a.png", "image/png", noise()), "a.png");
            var made = CompletableFuture.supplyAsync(() -> store.makeCopies(file, 1000));
            while (!made.isDone()) {
                assertThat(store.picture(file.storedName(), file.storedName() + "-t", true, "small")).as("small").isPresent();
                assertThat(store.picture(file.storedName(), file.storedName() + "-t", false, "shown")).as("shown").isPresent();
            }
            assertThat(made.join()).isPresent();
            assertThat(store.find(file.storedName() + "-s")).isPresent();
            assertThat(store.find(file.storedName() + "-t")).isPresent();
        }
    }

    private static byte[] noise() throws Exception {
        var image = new BufferedImage(1200, 900, BufferedImage.TYPE_INT_RGB);
        var random = new Random(7);
        for (int x = 0; x < image.getWidth(); x++) {
            for (int y = 0; y < image.getHeight(); y++) {
                image.setRGB(x, y, random.nextInt(0xFFFFFF));
            }
        }
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
