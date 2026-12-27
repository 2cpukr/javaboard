package com.javaboard.service.banner;

import com.javaboard.domain.common.ImageType;
import com.javaboard.service.storage.ImageDimensions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import java.awt.Dimension;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.javaboard.support.TestPictures.noise;
import static com.javaboard.support.TestPictures.png;
import static org.assertj.core.api.Assertions.assertThat;

/** Every page with a banner asks for its picture's size, so the file is looked at only once. */
class BannerImageStoreTest {

    @Test
    void aPicturesFileIsReadOnceForItsSize(@TempDir Path folder) throws Exception {
        var store = new BannerImageStore(folder, DataSize.ofMegabytes(2));
        var picture = store.store(png(1640, 200), ImageType.PNG);
        var broken = store.store(new byte[]{1, 2, 3}, ImageType.PNG);
        assertThat(store.sizeOf(picture)).contains(new Dimension(1640, 200));
        assertThat(store.sizeOf(broken)).isEmpty();
        assertThat(store.sizeOf(null)).isEmpty();

        for (var name : new String[]{picture, broken}) {
            Files.write(folder.resolve(name), png(30, 20));
        }
        assertThat(store.sizeOf(picture)).as("not read again").contains(new Dimension(1640, 200));
        assertThat(store.sizeOf(broken)).as("nor is one that does not tell").isEmpty();
    }

    /** Every page with the banner takes this file, so it is the smaller one; the uploaded one stays for the administrators. */
    @Test
    void pagesShowTheSmallerFileAndTheTwoGoTogether(@TempDir Path folder) throws Exception {
        var store = new BannerImageStore(folder, DataSize.ofMegabytes(2));
        var uploaded = store.upload(new MockMultipartFile("file", "a.png", "image/png", noise(300, 60)));
        var smaller = uploaded.imageFile().replace(".png", ".webp");
        assertThat(uploaded.url()).isEqualTo("/site-images/" + uploaded.imageFile());
        assertThat(store.shownUrl(uploaded.imageFile())).isEqualTo("/site-images/" + smaller);
        assertThat(Files.size(folder.resolve(smaller))).isLessThan(Files.size(folder.resolve(uploaded.imageFile())));
        assertThat(ImageDimensions.of(folder.resolve(smaller))).contains(new Dimension(300, 60));

        var small = store.upload(new MockMultipartFile("file", "b.png", "image/png", png(30, 20)));
        assertThat(store.shownUrl(small.imageFile())).as("nothing to gain").isEqualTo(small.url());
        assertThat(store.shownUrl(null)).isNull();

        store.delete(uploaded.imageFile());
        assertThat(folder.toFile().list()).containsExactly(small.imageFile());
    }
}
