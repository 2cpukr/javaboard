package com.javaboard.service.attachment;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.service.storage.LocalFiles;
import com.javaboard.service.system.JobLabel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * Every week, removes files in the attachment folder ({@link AttachmentStore}) that no row has: a file is written
 * before its post is saved and removed again when the save fails, but a server stopped at that moment (power cut,
 * killed) leaves it on the disk (user decision 2026-12-20: "이런 파일도 다 지워줘"). Each module that keeps files there
 * says which names are its ({@link AttachmentFolderUse}); a file and its copies ({@code -t}, {@code -s}) stay while
 * its name is used. Only files untouched for a day are looked at, so an upload being saved is never taken; half
 * written uploads of that age go too; files the site did not name are left alone.
 */
@Component
public class AttachmentFolderCleanup {

    /** How long a file is left before it is looked at. */
    static final Duration KEPT = Duration.ofDays(1);
    /** Names checked with one query per module. */
    static final int BATCH = 500;

    private static final Logger log = LoggerFactory.getLogger(AttachmentFolderCleanup.class);

    private final AttachmentStore store;
    private final List<AttachmentFolderUse> uses;

    public AttachmentFolderCleanup(AttachmentStore store, List<AttachmentFolderUse> uses) {
        this.store = store;
        this.uses = uses;
    }

    @JobLabel("주인 없는 첨부 파일 지우기")
    @Scheduled(cron = "${javaboard.attachment.folder-cleanup-cron:0 50 4 * * SUN}",
            zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public void run() throws IOException {
        int removed = removeUnusedChangedBefore(Instant.now().minus(KEPT));
        if (removed > 0) {
            log.info("Removed {} file(s) no post or editor image has from the attachment folder", removed);
        }
    }

    /** Removes the files nothing has that were last changed before {@code before}; returns how many. */
    public int removeUnusedChangedBefore(Instant before) throws IOException {
        if (uses.isEmpty()) {
            return 0;
        }
        int[] removed = {0};
        try {
            store.filesChangedBefore(before, folder -> removed[0] += removeUnused(folder));
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        return removed[0];
    }

    private int removeUnused(List<Path> folder) {
        int removed = 0;
        var owners = new HashMap<String, List<Path>>();
        for (var file : folder) {
            var name = file.getFileName().toString();
            if (AttachmentStore.unfinished(name)) {
                LocalFiles.delete(file);
                removed++;
            } else {
                AttachmentStore.ownerOf(name).ifPresent(owner -> owners.computeIfAbsent(owner, key -> new ArrayList<>()).add(file));
            }
        }
        var names = new ArrayList<>(owners.keySet());
        for (int from = 0; from < names.size(); from += BATCH) {
            var batch = names.subList(from, Math.min(names.size(), from + BATCH));
            var used = new HashSet<String>();
            uses.forEach(use -> used.addAll(use.inUse(batch)));
            for (var name : batch) {
                if (!used.contains(name)) {
                    removed += delete(owners, name);
                }
            }
        }
        return removed;
    }

    private static int delete(Map<String, List<Path>> owners, String name) {
        var files = owners.get(name);
        LocalFiles.delete(files.toArray(Path[]::new));
        return files.size();
    }
}
