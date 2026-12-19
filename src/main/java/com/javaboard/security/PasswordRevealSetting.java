package com.javaboard.security;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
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
 * Whether password fields have an eye button that shows what was typed: site setting {@value #KEY} (group "로그인",
 * on by default). The web pages load {@code site-ui/password-reveal.js} only while it is on (templates use
 * {@code @passwordReveal}); the app reads it from {@code GET /api/v1/app} ({@code passwordReveal}).
 */
@Component("passwordReveal")
public class PasswordRevealSetting implements SiteSettingDefinitions {

    public static final String KEY = "login.password_reveal";

    private final CachedSetting<Boolean> enabled;

    public PasswordRevealSetting(SiteSettingRepository settings,
                                 @Value("${javaboard.member.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.enabled = new CachedSetting<>(settings, KEY, value -> Optional.of(Boolean.parseBoolean(value.trim())),
                true, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LOGIN;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.bool(KEY, true,
                "비밀번호 칸에 눈 아이콘(입력한 비밀번호 보기) 표시 — 웹 로그인·가입·변경과 관리자 화면, 앱"));
    }

    public boolean enabled() {
        return enabled.get();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            enabled.evict();
        }
    }
}
