package com.javaboard.service.member.icon;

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
 * Nickname icons (group "회원"): {@value #ENABLED_KEY} (off by default; while off nobody uploads one and nicknames are
 * shown as text), the largest upload {@value #MAX_KB_KEY} (KB), and the size shown next to posts: height
 * {@value #HEIGHT_KEY} and widest {@value #MAX_WIDTH_KEY} (CSS pixels; the file is kept at twice that for sharp
 * screens). Templates use {@code @memberIconSettings}.
 */
@Component("memberIconSettings")
public class MemberIconSettings implements SiteSettingDefinitions {

    public static final String ENABLED_KEY = "member.icon_enabled";
    public static final String MAX_KB_KEY = "member.icon_max_kb";
    public static final String HEIGHT_KEY = "member.icon_height";
    public static final String MAX_WIDTH_KEY = "member.icon_max_width";
    private static final List<String> KEYS = List.of(ENABLED_KEY, MAX_KB_KEY, HEIGHT_KEY, MAX_WIDTH_KEY);

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Integer> maxKb;
    private final CachedSetting<Integer> height;
    private final CachedSetting<Integer> maxWidth;

    public MemberIconSettings(SiteSettingRepository settings,
                              @Value("${javaboard.member.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.enabled = new CachedSetting<>(settings, ENABLED_KEY, value -> Optional.of(Boolean.parseBoolean(value.trim())),
                false, cacheTtl);
        this.maxKb = number(settings, cacheTtl, MAX_KB_KEY, 50, 5, 1_000);
        this.height = number(settings, cacheTtl, HEIGHT_KEY, 20, 12, 64);
        this.maxWidth = number(settings, cacheTtl, MAX_WIDTH_KEY, 80, 20, 320);
    }

    private static CachedSetting<Integer> number(SiteSettingRepository settings, Duration ttl, String key, int fallback,
                                                 int min, int max) {
        return new CachedSetting<>(settings, key,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, min, max, fallback)), fallback, ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MEMBER;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                SiteSettingDefinition.bool(ENABLED_KEY, false, "닉네임 아이콘 사용 (회원이 올린 그림을 닉네임 대신 보여 줌)"),
                SiteSettingDefinition.number(MAX_KB_KEY, 50, 5, 1_000, "닉네임 아이콘 파일 최대 크기(KB) (5~1000, 기본 50)",
                        "닉네임 아이콘 파일 최대 크기는 5~1000 사이의 정수로 입력하세요."),
                SiteSettingDefinition.number(HEIGHT_KEY, 20, 12, 64, "닉네임 아이콘 높이(px) (12~64, 기본 20, 바꾸면 그 뒤 올린 아이콘부터)",
                        "닉네임 아이콘 높이는 12~64 사이의 정수로 입력하세요."),
                SiteSettingDefinition.number(MAX_WIDTH_KEY, 80, 20, 320, "닉네임 아이콘 최대 너비(px) (20~320, 기본 80, 바꾸면 그 뒤 올린 아이콘부터)",
                        "닉네임 아이콘 최대 너비는 20~320 사이의 정수로 입력하세요."));
    }

    public boolean enabled() {
        return enabled.get();
    }

    public int maxKb() {
        return maxKb.get();
    }

    /** Shown height in CSS pixels. */
    public int height() {
        return height.get();
    }

    /** Widest shown width in CSS pixels. */
    public int maxWidth() {
        return maxWidth.get();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEYS.contains(event.key())) {
            enabled.evict();
            maxKb.evict();
            height.evict();
            maxWidth.evict();
        }
    }
}
