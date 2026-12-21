package com.javaboard.service.system;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * When the operations watches raise their admin alerts, changed on the settings screen (사용자 요청 2026-12-21: .env
 * 말고 관리자 설정): {@value #DISK_KEY} (percent of a disk left free, 10) for {@link DiskSpaceCheck} and
 * {@value #POOL_WAIT_KEY} (seconds requests wait for a database connection, 60) for {@link DatabasePoolWatch}.
 */
@Component
public class OperationsAlertSettings implements SiteSettingDefinitions {

    public static final String DISK_KEY = "alert.disk_min_free_percent";
    public static final String POOL_WAIT_KEY = "alert.db_pool_wait_seconds";
    static final NumberSetting DISK = new NumberSetting(DISK_KEY, 10, 1, 90);
    static final NumberSetting POOL_WAIT = new NumberSetting(POOL_WAIT_KEY, 60, 20, 3600);

    private final CachedSetting<Integer> diskMinFreePercent;
    private final CachedSetting<Integer> poolWaitSeconds;

    public OperationsAlertSettings(SettingCache settings,
                                   @Value("${javaboard.monitor.settings-cache-ttl:60s}") Duration ttl) {
        this.diskMinFreePercent = settings.number(DISK, ttl);
        this.poolWaitSeconds = settings.number(POOL_WAIT, ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.ALERT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                DISK.definition("디스크 공간 부족 알림(%): 업로드 폴더나 서버 폴더의 디스크 남은 공간이 이보다 적으면 "
                        + "하루 한 번(새벽 5시) 관리자 알림 (1~90)", "디스크 공간 부족 알림은 1~90 사이의 정수(%)로 입력하세요."),
                POOL_WAIT.definition("DB 연결 부족 알림(초): 요청들이 DB 연결을 이보다 오래 기다리면 관리자 알림 (20~3600)",
                        "DB 연결 부족 알림은 20~3600 사이의 정수(초)로 입력하세요."));
    }

    public int diskMinFreePercent() {
        return diskMinFreePercent.get();
    }

    public Duration dbPoolWait() {
        return Duration.ofSeconds(poolWaitSeconds.get());
    }
}
