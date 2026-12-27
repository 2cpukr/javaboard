package com.javaboard.service.banner;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.service.system.FileCleanupGuard;
import com.javaboard.service.system.JobLabel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;

/**
 * Every night, removes images in the banner image folder ({@link BannerImageStore}) that nothing uses
 * ({@link BannerFolderUse}: banners, popup backgrounds and editor images) and that were uploaded more than a day before:
 * the banner and popup dialogs keep an image as soon as it is chosen, so one chosen and then left unsaved (the dialog
 * closed, another image chosen) would otherwise stay on the disk for good. A day's wait keeps an image an administrator
 * is still about to save. {@link FileCleanupGuard} stops it when too many images have no row (a wrong or old database).
 */
@Component
public class BannerImageCleanup {

    /** How long an unused image is kept, so a dialog still open can save it. */
    static final Duration KEPT = Duration.ofDays(1);

    private static final Logger log = LoggerFactory.getLogger(BannerImageCleanup.class);

    private final BannerImageStore images;
    private final List<BannerFolderUse> uses;
    private final FileCleanupGuard guard;

    public BannerImageCleanup(BannerImageStore images, List<BannerFolderUse> uses, FileCleanupGuard guard) {
        this.images = images;
        this.uses = uses;
        this.guard = guard;
    }

    @JobLabel("저장하지 않은 배너·팝업 이미지 지우기")
    @Scheduled(cron = "${javaboard.banner.image-cleanup-cron:0 40 4 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public void run() {
        removeUnusedWrittenBefore(Instant.now().minus(KEPT));
    }

    /** Removes the images nothing uses that were written before {@code before}; returns how many. */
    public int removeUnusedWrittenBefore(Instant before) {
        // Listed before the names in use are read, so an image saved in between counts as used.
        var candidates = images.namesWrittenBefore(before);
        if (candidates.isEmpty()) {
            return 0;
        }
        // Without the type, so the smaller file of a banner's image counts as used with it.
        var used = new HashSet<String>();
        uses.forEach(use -> use.namesInUse().forEach(name -> used.add(BannerImageStore.withoutType(name))));
        var unused = candidates.stream().filter(name -> !used.contains(BannerImageStore.withoutType(name))).toList();
        if (unused.isEmpty() || !guard.allows("배너·팝업 이미지", unused.size(), candidates.size())) {
            return 0;
        }
        unused.forEach(images::delete);
        log.info("Removed {} unused image(s) from the banner folder", unused.size());
        return unused.size();
    }
}
