package com.javaboard.service.attendance;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.attendance.AttendanceCheckRepository;
import com.javaboard.service.system.JobLabel;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Clears the address hashes of past days every night just after midnight of the storage time zone: they only keep one
 * attendance per address on their own day ({@link AttendanceLimits}).
 */
@Component
public class AttendanceIpPurge {

    private final AttendanceCheckRepository checks;
    private final StorageTimeZone storageTimeZone;

    public AttendanceIpPurge(AttendanceCheckRepository checks, StorageTimeZone storageTimeZone) {
        this.checks = checks;
        this.storageTimeZone = storageTimeZone;
    }

    @JobLabel("출석 IP 해시 지우기")
    @Scheduled(cron = "${javaboard.attendance.ip-purge-cron:0 7 0 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    @Transactional
    public void run() {
        purgeBefore(LocalDate.now(storageTimeZone.zone()));
    }

    /** Clears the hashes of days before {@code day}; returns how many rows changed. */
    @Transactional
    public int purgeBefore(LocalDate day) {
        return checks.clearAddressHashes(day);
    }
}
