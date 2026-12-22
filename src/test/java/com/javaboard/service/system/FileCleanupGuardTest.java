package com.javaboard.service.system;

import com.javaboard.service.attachment.AttachmentFolderCleanup;
import com.javaboard.service.attachment.AttachmentFolderUse;
import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.banner.BannerFolderUse;
import com.javaboard.service.banner.BannerImageCleanup;
import com.javaboard.service.banner.BannerImageStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.unit.DataSize;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** The cleanups of uploaded files stop, and tell administrators, when a wrong database has no row for them. */
class FileCleanupGuardTest {

    private static final Instant ALL = Instant.now().plusSeconds(3600);

    private final AdminAlerts alerts = mock(AdminAlerts.class);

    @Test
    void aFewFilesOrASmallShareGoAndMoreRaiseTheAlert() {
        var guard = new FileCleanupGuard(10, alerts);
        assertThat(guard.allows("첨부 파일", 10, 10)).as("a few").isTrue();
        assertThat(guard.allows("첨부 파일", 100, 1000)).as("a tenth").isTrue();
        verify(alerts, never()).raise(any(), any(), any(), any());
        assertThat(guard.allows("첨부 파일", 101, 1000)).isFalse();
        verify(alerts).raise(eq(FileCleanupGuard.KIND), eq("files:첨부 파일"), any(), contains("1000개 중 101개"));
        assertThat(new FileCleanupGuard(100, alerts).allows("첨부 파일", 1000, 1000)).as("no limit").isTrue();
    }

    @Test
    void attachmentsStayWhenTheDatabaseHasNoneOfThem(@TempDir Path folder) throws IOException {
        for (int i = 0; i < 30; i++) {
            var name = "%032x".formatted(i * 7919L + ((long) i << 40));
            var place = Files.createDirectories(folder.resolve(name.substring(0, 2)));
            Files.writeString(place.resolve(name), "x");
            Files.writeString(place.resolve(name + "-t"), "x");
        }
        var halfWritten = Files.writeString(folder.resolve("00").resolve("upload-1.part"), "x");
        AttachmentFolderUse empty = names -> Set.of();
        var store = new AttachmentStore(folder, null);

        var cleanup = new AttachmentFolderCleanup(store, List.of(empty), new FileCleanupGuard(10, alerts));
        assertThat(cleanup.removeUnusedChangedBefore(ALL)).as("the half written upload only").isEqualTo(1);
        assertThat(halfWritten).doesNotExist();
        assertThat(count(folder)).isEqualTo(60);
        verify(alerts).raise(eq(FileCleanupGuard.KIND), any(), any(), contains("30개 중 30개"));

        // The administrator checked the database and took the limit away.
        cleanup = new AttachmentFolderCleanup(store, List.of(empty), new FileCleanupGuard(100, alerts));
        assertThat(cleanup.removeUnusedChangedBefore(ALL)).isEqualTo(60);
        assertThat(count(folder)).isZero();
    }

    @Test
    void bannerImagesStayWhenTheDatabaseHasNoneOfThem(@TempDir Path folder) throws IOException {
        for (int i = 0; i < 30; i++) {
            Files.writeString(folder.resolve("%032x.png".formatted(i)), "x");
        }
        BannerFolderUse empty = Set::of;
        var cleanup = new BannerImageCleanup(new BannerImageStore(folder, DataSize.ofMegabytes(2)), List.of(empty),
                new FileCleanupGuard(10, alerts));
        assertThat(cleanup.removeUnusedWrittenBefore(ALL)).isZero();
        assertThat(count(folder)).isEqualTo(30);
        verify(alerts).raise(eq(FileCleanupGuard.KIND), eq("files:배너·팝업 이미지"), any(), any());
    }

    private static long count(Path folder) throws IOException {
        try (var files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile).count();
        }
    }
}
