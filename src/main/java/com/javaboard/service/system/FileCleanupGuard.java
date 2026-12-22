package com.javaboard.service.system;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Asked by a job that deletes uploaded files no row has, before it deletes. Such files are few, so many of them at
 * once mean that the server is on another database (an empty one, one restored from an old backup) and the files are
 * someone's: then nothing is deleted and administrators get the alert {@value #KIND}. An administrator who has checked
 * the database and wants them gone raises {@code javaboard.file-cleanup.max-percent} (100: no limit) for a while.
 */
@Component
public class FileCleanupGuard {

    public static final String KIND = "FILE_CLEANUP_STOPPED";
    /** This many files go whatever their share, so a small folder is still cleaned. */
    static final int FEW = 10;

    private final int maxPercent;
    private final AdminAlerts alerts;

    public FileCleanupGuard(@Value("${javaboard.file-cleanup.max-percent:10}") int maxPercent, AdminAlerts alerts) {
        this.maxPercent = maxPercent;
        this.alerts = alerts;
    }

    /**
     * Whether {@code unused} of the {@code total} files looked at in a folder may be deleted; raises the alert when not.
     *
     * @param folder what the files are, as administrators call them (첨부 파일)
     */
    public boolean allows(String folder, long unused, long total) {
        if (unused <= FEW || unused * 100 <= total * maxPercent) {
            return true;
        }
        alerts.raise(KIND, "files:" + folder, "파일 청소 멈춤: " + folder,
                folder + " " + total + "개 중 " + unused + "개를 쓰는 글이나 화면이 DB에 없어 지우지 않았습니다. 다른 DB나 옛 백업에 "
                        + "연결돼 있지 않은지 먼저 확인하세요. DB가 맞고 지워도 되면 JAVABOARD_FILE_CLEANUP_MAX_PERCENT를 "
                        + "100으로 두고 다시 켜면 다음 청소 때 지웁니다.");
        return false;
    }
}
