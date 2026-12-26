package com.javaboard.service.attachment;

import com.javaboard.support.TestPictures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

class PictureCopiesTest {

    /** Someone who opens a picture while its copies are being written gets the picture as uploaded, never a half-written copy. */
    @Test
    void aPictureIsThereAllTheWhileItsCopiesAreMade(@TempDir Path directory) throws Exception {
        var store = new AttachmentStore(directory);
        for (int round = 0; round < 5; round++) {
            var file = store.store(new MockMultipartFile("file", "a.png", "image/png", TestPictures.noise(1200, 900)), "a.png");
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
}
