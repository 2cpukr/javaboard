package com.javaboard.service.block;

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
import java.util.stream.Collectors;

/**
 * The text served at {@code /robots.txt} (site setting {@value #KEY}, edited on /admin/bot-block): asks well-behaved
 * crawlers to stay out of private areas and search results. Crawlers that ignore it are blocked by their User-Agent ({@link UserAgentRules}).
 */
@Component
public class RobotsTxt implements SiteSettingDefinitions {

    public static final String KEY = "seo.robots_txt";
    public static final int MAX_LENGTH = 10_000;
    static final String DEFAULT = String.join("\n", "User-agent: *", "Disallow: /admin/", "Disallow: /api/",
            "Disallow: /my/", "Disallow: /messages/", "Disallow: /notifications/",
            // Search results (site search, a board's ?q=): endless addresses that only cost the server.
            "Disallow: /search", "Disallow: /boards/*q=");
    public static final String INVALID = "robots.txt는 %,d자까지 입력할 수 있습니다.".formatted(MAX_LENGTH);

    private final CachedSetting<String> text;

    public RobotsTxt(SiteSettingRepository repository, @Value("${javaboard.bot-block.cache-ttl:30s}") Duration cacheTtl) {
        this.text = new CachedSetting<>(repository, KEY, RobotsTxt::normalize, DEFAULT, cacheTtl);
    }

    /** Lines with trailing spaces removed and line breaks as {@code \n}; empty when too long. */
    public static Optional<String> normalize(String value) {
        var text = (value == null ? "" : value).lines().map(String::stripTrailing)
                .collect(Collectors.joining("\n")).strip();
        return text.length() > MAX_LENGTH ? Optional.empty() : Optional.of(text);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SITE;
    }

    @Override
    public String settingsPage() {
        return "/admin/bot-block";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", DEFAULT,
                "/robots.txt 내용 (관리자 > 봇 차단 화면에서 수정)", RobotsTxt::normalize, INVALID));
    }

    public String text() {
        return text.get();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            text.evict();
        }
    }
}
