package com.javaboard.security.social;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * How long a new SNS account waits in the session for the sign-up page (or the existing account's password):
 * site setting {@value #KEY} in minutes, default {@value #DEFAULT_MINUTES}. Many people leave the sign-up page open a
 * while (reading the terms), so the administrator can lengthen it; the session itself is kept at least that long
 * ({@link SocialSession#hold}).
 */
@Component
public class SocialSignupWait implements SiteSettingDefinitions {

    public static final String KEY = "social.signup_wait_minutes";
    static final int DEFAULT_MINUTES = 30;
    static final int MIN_MINUTES = 5;
    static final int MAX_MINUTES = 1440;

    private final CachedSetting<Integer> minutes;

    public SocialSignupWait(SiteSettingRepository settings,
                            @Value("${javaboard.social.settings-cache-ttl:60s}") Duration ttl) {
        this.minutes = new CachedSetting<>(settings, KEY, value -> Optional.of(SiteSettingDefinition
                .clampedNumber(value, MIN_MINUTES, MAX_MINUTES, DEFAULT_MINUTES)), DEFAULT_MINUTES, ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LOGIN;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT_MINUTES, MIN_MINUTES, MAX_MINUTES,
                "SNS로 처음 들어온 사람이 가입 화면(약관 동의·닉네임)을 마칠 때까지 기다리는 시간(분). "
                        + "지나면 SNS 로그인부터 다시 (5~1440, 기본 30)",
                "SNS 가입 대기 시간은 5~1440분 사이의 정수로 입력하세요."));
    }

    public Duration duration() {
        return Duration.ofMinutes(minutes.get());
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            minutes.evict();
        }
    }
}
