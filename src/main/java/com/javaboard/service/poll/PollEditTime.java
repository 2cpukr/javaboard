package com.javaboard.service.poll;

import com.javaboard.domain.poll.Poll;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * How long a poll nobody voted on yet may be changed after its post was written (user decision 2026-12-29): site setting
 * {@value #KEY} (60 minutes; 0: not at all). From then on, as once a member voted, only its end may change. The setting is
 * kept in memory, so this needs no query.
 */
@Component
public class PollEditTime implements SiteSettingDefinitions {

    public static final String KEY = "poll.edit_minutes";
    private static final NumberSetting SETTING = new NumberSetting(KEY, 60, 0, 10080);

    private final CachedSetting<Integer> minutes;

    public PollEditTime(SettingCache settings) {
        this.minutes = settings.number(SETTING);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SETTING.definition(
                "글쓴이가 글을 올린 뒤 몇 분 동안 투표를 고칠 수 있는지 (투표한 회원이 없을 때만, 0이면 올린 뒤 고칠 수 없음, 0~10080). "
                        + "마감 일시 변경과 지금 마감은 언제나 됩니다",
                "투표를 고칠 수 있는 시간은 0~10080 사이의 정수(분)로 입력하세요."));
    }

    /** The site setting. */
    public int minutes() {
        return minutes.get();
    }

    /** Whether only the end of the poll may change at {@code now}. */
    public boolean onlyEnd(Poll poll, boolean voted, Instant now) {
        return voted || !now.isBefore(poll.getCreatedAt().plus(Duration.ofMinutes(minutes.get())));
    }
}
