package com.javaboard.service.board;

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

/** How many comments (not counting their replies) a post page shows at once: site setting {@value #KEY}. */
@Component
public class CommentPageSize implements SiteSettingDefinitions {

    public static final String KEY = "comment.page_size";
    static final int DEFAULT = 50;
    static final int MIN = 5;
    static final int MAX = 500;

    private final CachedSetting<Integer> setting;

    public CommentPageSize(SiteSettingRepository settings,
                           @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.setting = new CachedSetting<>(settings, KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, MIN, MAX, DEFAULT)), DEFAULT,
                settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT, MIN, MAX,
                "글 화면에서 한 페이지에 보여 줄 댓글 수 (답글은 그 댓글과 함께, 5~500)",
                "한 페이지 댓글 수는 5~500 사이의 정수로 입력하세요."));
    }

    public int get() {
        return setting.get();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            setting.evict();
        }
    }
}
