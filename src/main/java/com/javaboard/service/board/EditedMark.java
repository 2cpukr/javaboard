package com.javaboard.service.board;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Whether a post or comment shows that it was edited (the post's edit time, the comment's "수정됨"), web and app: it
 * was changed more than a second after it was written, and the change is at most site setting {@value #KEY} days old
 * (3; 0: never shown). Steps that are not edits (a notice, a moderator's secret switch, counts) keep the change time.
 * The setting is kept in memory, so this needs no query.
 */
@Component
public class EditedMark implements SiteSettingDefinitions {

    public static final String KEY = "board.edited_mark_days";
    static final int DEFAULT = 3;
    static final int MAX = 3650;

    private final CachedSetting<Integer> days;

    public EditedMark(SiteSettingRepository settings,
                      @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.days = new CachedSetting<>(settings, KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX, DEFAULT)), DEFAULT,
                settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT, 0, MAX,
                "글·댓글의 \"수정됨\"(글은 수정 시각)을 수정한 뒤 며칠 동안 보일지 (0이면 보이지 않음, 0~3650)",
                "\"수정됨\" 표시 기간은 0~3650 사이의 정수(일)로 입력하세요."));
    }

    /** Whether something written at {@code createdAt} and last changed at {@code updatedAt} shows as edited at {@code now}. */
    public boolean shows(Instant createdAt, Instant updatedAt, Instant now) {
        if (updatedAt == null || createdAt == null || !updatedAt.isAfter(createdAt.plusSeconds(1))) {
            return false;
        }
        return now.isBefore(updatedAt.plus(Duration.ofDays(days.get())));
    }
}
