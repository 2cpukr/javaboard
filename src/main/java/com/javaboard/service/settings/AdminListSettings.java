package com.javaboard.service.settings;

import com.javaboard.repository.settings.SiteSettingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Reads admin list options from {@code site_settings}.
 * Reads the repository directly because {@link SiteSettingService} already depends on the audit service.
 * The page size is kept in memory for {@code javaboard.admin.page-size-cache-ttl} (default 60s), and dropped as soon
 * as the setting is saved ({@link SiteSettingChangedEvent}); another server instance sees a change within the TTL.
 */
@Component
public class AdminListSettings implements SiteSettingDefinitions {

    public static final String PAGE_SIZE_KEY = "admin.page_size";
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MIN_PAGE_SIZE = 1;
    public static final int MAX_PAGE_SIZE = 100;

    private final CachedSetting<Integer> setting;

    public AdminListSettings(SiteSettingRepository repository,
                             @Value("${javaboard.admin.page-size-cache-ttl:60s}") Duration cacheTtl) {
        this.setting = new CachedSetting<>(repository, PAGE_SIZE_KEY,
                value -> Optional.of(parsePageSize(value)), DEFAULT_PAGE_SIZE, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SITE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(PAGE_SIZE_KEY, DEFAULT_PAGE_SIZE, MIN_PAGE_SIZE, MAX_PAGE_SIZE,
                "관리자 화면 목록 한 페이지당 건수 (" + MIN_PAGE_SIZE + "~" + MAX_PAGE_SIZE + ")",
                "목록 건수는 " + MIN_PAGE_SIZE + "~" + MAX_PAGE_SIZE + " 사이의 정수여야 합니다."));
    }

    /**
     * Rows per page for admin list screens. A missing or non-numeric value falls back to
     * {@value #DEFAULT_PAGE_SIZE}; values outside {@value #MIN_PAGE_SIZE}..{@value #MAX_PAGE_SIZE} are clamped.
     */
    @Transactional(readOnly = true)
    public int pageSize() {
        return setting.get();
    }

    /** Drops the remembered value, so the next call reads the database again. */
    public void evict() {
        setting.evict();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (PAGE_SIZE_KEY.equals(event.key())) {
            evict();
        }
    }

    /** A whole number from {@value #MIN_PAGE_SIZE} to {@value #MAX_PAGE_SIZE}, as stored; empty otherwise. */
    static Optional<String> validPageSize(String value) {
        return SiteSettingDefinition.wholeNumber(value, MIN_PAGE_SIZE, MAX_PAGE_SIZE);
    }

    static int parsePageSize(String value) {
        return SiteSettingDefinition.clampedNumber(value, MIN_PAGE_SIZE, MAX_PAGE_SIZE, DEFAULT_PAGE_SIZE);
    }
}
