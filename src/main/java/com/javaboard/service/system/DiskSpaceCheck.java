package com.javaboard.service.system;

import com.javaboard.config.StorageTimeZone;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * Raises the admin alert {@value #KIND} once a day when a disk the server writes to has less than the site setting {@value OperationsAlertSettings#DISK_KEY} (10%) of its space free: the upload
 * folders (attachments, banners and the other public images) and the server's working folder (logs of the app, the
 * member ledger). One look at the file system per folder; folders on the same disk are told once.
 */
@Component
public class DiskSpaceCheck {

    public static final String KIND = "DISK_LOW";
    private static final Logger log = LoggerFactory.getLogger(DiskSpaceCheck.class);
    private static final long GB = 1024L * 1024 * 1024;

    private final List<Path> folders;
    private final IntSupplier minFreePercent;
    private final AdminAlerts alerts;

    @Autowired
    public DiskSpaceCheck(@Value("${javaboard.attachment.upload-dir:./data/attachments}") Path attachments,
                          @Value("${javaboard.banner.upload-dir:./data/banners}") Path banners,
                          OperationsAlertSettings settings, AdminAlerts alerts) {
        this(attachments, banners, settings::diskMinFreePercent, alerts);
    }

    DiskSpaceCheck(Path attachments, Path banners, IntSupplier minFreePercent, AdminAlerts alerts) {
        this.folders = List.of(attachments, banners, Path.of("."));
        this.minFreePercent = minFreePercent;
        this.alerts = alerts;
    }

    @JobLabel("디스크 남은 공간 확인")
    @Scheduled(cron = "${javaboard.monitor.disk-cron:0 0 5 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public void scheduledCheck() {
        check();
    }

    /** Checks every folder's disk; returns the folders found short of space. */
    public List<Path> check() {
        Map<String, Path> byDisk = new LinkedHashMap<>();
        for (var folder : folders) {
            var existing = folder.toAbsolutePath().normalize();
            while (existing != null && !Files.exists(existing)) {
                existing = existing.getParent();
            }
            if (existing == null) {
                continue;
            }
            try {
                byDisk.putIfAbsent(Files.getFileStore(existing).name(), existing);
            } catch (IOException e) {
                log.warn("Disk of {} could not be read: {}", existing, e.toString());
            }
        }
        int minFree = minFreePercent.getAsInt();
        var low = new ArrayList<Path>();
        byDisk.values().forEach(folder -> {
            try {
                var store = Files.getFileStore(folder);
                long total = store.getTotalSpace();
                long free = store.getUsableSpace();
                if (total > 0 && free * 100 < total * minFree) {
                    low.add(folder);
                    alerts.raise(KIND, "disk:" + folder, "디스크 공간 부족",
                            folder + " 디스크의 남은 공간이 " + (free / GB) + "GB(" + (free * 100 / total) + "%)입니다. "
                                    + "오래된 백업·로그를 지우거나 디스크를 늘리세요.");
                }
            } catch (IOException e) {
                log.warn("Disk of {} could not be read: {}", folder, e.toString());
            }
        });
        return low;
    }
}
