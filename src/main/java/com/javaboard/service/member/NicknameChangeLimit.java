package com.javaboard.service.member;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.DurationText;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * How long after changing their nickname a member must wait to change it again (site setting
 * {@code member.nickname_change_wait}, group "회원", 7 days by default, "0" for no wait). Counted from the last change, by the member or an
 * administrator; the first change after signing up is free. Administrators editing members are not limited.
 */
@Component
public class NicknameChangeLimit implements SiteSettingDefinitions {

    public static final String KEY = "member.nickname_change_wait";
    /** For new sites; one that runs already keeps the value it has stored. */
    static final Duration DEFAULT = Duration.ofDays(7);

    private final CachedSetting<Duration> wait;
    private final DisplayTime displayTime;

    public NicknameChangeLimit(SettingCache cache, DisplayTime displayTime) {
        this.wait = cache.of(KEY, DurationText::parse, DEFAULT);
        this.displayTime = displayTime;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MEMBER;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(DurationText.setting(KEY, "닉네임을 바꾼 뒤 다시 바꿀 수 있기까지의 기간(예: 30일, 12시간, 0이면 제한 없음). 가입 뒤 첫 변경과 관리자가 고치는 것은 바로 됨", DEFAULT));
    }

    /** Refuses (400 on the nickname field) a member's new nickname while the wait since the last change runs. */
    public void requireAllowed(UserProfile profile, String nickname) {
        var changedAt = profile.getNicknameChangedAt();
        if (nickname.equals(profile.getNickname()) || changedAt == null) {
            return;
        }
        var period = wait.get();
        var allowed = changedAt.plus(period);
        if (!period.isZero() && Instant.now().isBefore(allowed)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "nickname", "닉네임은 바꾼 뒤 "
                    + DurationText.subject(period) + " 지나야 다시 바꿀 수 있습니다. "
                    + displayTime.format(allowed) + "부터 바꿀 수 있습니다.");
        }
    }

    /**
     * When the member may change their nickname again (as the site shows times), or empty when they may now: shown
     * under the nickname on the member's page.
     */
    public java.util.Optional<String> nextChange(UserProfile profile) {
        var changedAt = profile.getNicknameChangedAt();
        var period = wait.get();
        if (changedAt == null || period.isZero() || !Instant.now().isBefore(changedAt.plus(period))) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(displayTime.formatMinutes(changedAt.plus(period)));
    }
}
