package com.javaboard.service.board;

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
 * How long what was made with a post (its poll; its giveaway or ladder) may be changed after the post was written, while
 * no member joined it (user decisions 2026-12-29): one site setting for them all, {@value #KEY} (60 minutes; 0: not at
 * all). The setting is kept in memory, so this needs no query.
 */
@Component
public class PostPartEditTime implements SiteSettingDefinitions {

    public static final String KEY = "poll.edit_minutes";
    private static final NumberSetting SETTING = new NumberSetting(KEY, 60, 0, 10080);

    private final CachedSetting<Integer> minutes;

    public PostPartEditTime(SettingCache settings) {
        this.minutes = settings.number(SETTING);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SETTING.definition(
                "글쓴이가 글을 올린 뒤 몇 분 동안 투표·나눔·사다리를 고칠 수 있는지 (참여한 회원이 없을 때만, 0이면 올린 뒤 고칠 수 없음, 0~10080). "
                        + "투표의 마감 일시 변경과 지금 마감, 나눔·사다리의 취소는 언제나 됩니다",
                "투표·나눔·사다리를 고칠 수 있는 시간은 0~10080 사이의 정수(분)로 입력하세요."));
    }

    /** The site setting. */
    public int minutes() {
        return minutes.get();
    }

    /** The site setting in words ("1시간", "30분"), {@code null} when nothing may be changed. */
    public String words() {
        int length = minutes.get();
        return length == 0 ? null : length % 60 == 0 ? length / 60 + "시간" : length + "분";
    }

    /** Whether what was made at {@code createdAt} may no longer be changed: a member {@code joined}, or its time is over. */
    public boolean over(Instant createdAt, boolean joined, Instant now) {
        return joined || !now.isBefore(createdAt.plus(Duration.ofMinutes(minutes.get())));
    }
}
