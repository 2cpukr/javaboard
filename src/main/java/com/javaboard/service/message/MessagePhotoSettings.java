package com.javaboard.service.message;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Whether members may send photos with a message ({@value #ENABLED_KEY}; switched off, photos already sent still show),
 * how many ({@value #COUNT_KEY}) and how large each may be ({@value #MEGABYTES_KEY}, never over the site's own file
 * limit). User decision 2026-12-25: photos only.
 */
@Component
public class MessagePhotoSettings implements SiteSettingDefinitions {

    public static final String ENABLED_KEY = "message.photo_enabled";
    public static final String COUNT_KEY = "message.photo_max_count";
    public static final String MEGABYTES_KEY = "message.photo_max_mb";
    private static final long MEGABYTE = 1024L * 1024;
    private static final SiteSettingDefinition ENABLED = SiteSettingDefinition.bool(ENABLED_KEY, true,
            "쪽지에 사진 첨부 (끄면 새로 붙일 수 없고, 이미 보낸 사진은 그대로 보임)");
    private static final NumberSetting COUNT = new NumberSetting(COUNT_KEY, 3, 1, 10);
    private static final NumberSetting MEGABYTES = new NumberSetting(MEGABYTES_KEY, 10, 1, 100);

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Integer> count;
    private final CachedSetting<Integer> megabytes;

    public MessagePhotoSettings(SettingCache cache) {
        this.enabled = cache.flag(ENABLED);
        this.count = cache.number(COUNT);
        this.megabytes = cache.number(MEGABYTES);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MESSAGE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(ENABLED,
                COUNT.definition("쪽지 한 통에 붙일 수 있는 사진 수(1~10)",
                        "쪽지 사진 수는 1~10 사이의 정수여야 합니다."),
                MEGABYTES.definition("쪽지 사진 1장의 최대 크기(MB, 1~100). 첨부 파일 1개의 최대 크기(attachment.max_file_mb)보다 크게는 안 됨",
                        "쪽지 사진 크기는 1~100 사이의 정수(MB)여야 합니다."));
    }

    /** The most photos a message may carry; 0 while switched off. */
    public int maxCount() {
        return enabled.get() ? count.get() : 0;
    }

    long maxBytes() {
        return megabytes.get() * MEGABYTE;
    }
}
