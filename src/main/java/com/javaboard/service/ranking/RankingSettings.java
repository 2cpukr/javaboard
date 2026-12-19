package com.javaboard.service.ranking;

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
 * How many places the member rankings show (site setting {@value #SIZE_KEY}, group "회원", default {@value #DEFAULT_SIZE},
 * 0 turns the rankings off: no page, no sidebar icon, no app list). Up to {@value #MAX_SIZE}; every counted period keeps
 * that many places, so raising it later shows more of periods already counted. Templates use {@code @rankingSettings}.
 */
@Component("rankingSettings")
public class RankingSettings implements SiteSettingDefinitions {

    public static final String SIZE_KEY = "ranking.size";
    public static final int DEFAULT_SIZE = 30;
    public static final int MAX_SIZE = 100;

    private final CachedSetting<Integer> size;

    public RankingSettings(SiteSettingRepository settings,
                           @Value("${javaboard.member.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.size = new CachedSetting<>(settings, SIZE_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX_SIZE, DEFAULT_SIZE)),
                DEFAULT_SIZE, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MEMBER;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(SIZE_KEY, DEFAULT_SIZE, 0, MAX_SIZE,
                "회원 순위에 보일 인원 (지난주·지난달의 포인트·게시글·댓글 순위, 0이면 순위 끔, 0~" + MAX_SIZE + ", 기본 "
                        + DEFAULT_SIZE + ")",
                "회원 순위 인원은 0~" + MAX_SIZE + " 사이의 정수로 입력하세요."));
    }

    /** Places shown in each list. */
    public int size() {
        return size.get();
    }

    /** Whether the rankings are on. */
    public boolean enabled() {
        return size() > 0;
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (SIZE_KEY.equals(event.key())) {
            size.evict();
        }
    }
}
