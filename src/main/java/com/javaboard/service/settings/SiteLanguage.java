package com.javaboard.service.settings;

import com.javaboard.repository.settings.SiteSettingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.IllformedLocaleException;
import java.util.Locale;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The language of the site's pages ({@code site_settings.site.language}), written into every page as
 * {@code <html lang="...">} so screen readers, translation and fonts pick the right language. Templates read it as
 * {@code ${@siteLanguage.tag()}}. Kept in memory for {@code javaboard.site.language-cache-ttl} (default 60s) and
 * dropped as soon as the setting is saved ({@link SiteSettingChangedEvent}).
 */
@Component("siteLanguage")
public class SiteLanguage implements SiteSettingDefinitions {

    public static final String KEY = "site.language";
    public static final String DEFAULT = "ko";

    private static final Set<String> ISO_LANGUAGES = Set.of(Locale.getISOLanguages());

    private final CachedSetting<String> setting;

    public SiteLanguage(SiteSettingRepository repository,
                        @Value("${javaboard.site.language-cache-ttl:60s}") Duration cacheTtl) {
        this.setting = new CachedSetting<>(repository, KEY, SiteLanguage::parse, DEFAULT, cacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SITE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", DEFAULT,
                "문서 언어: 모든 페이지의 html lang 값 (예: ko, en, en-US)",
                SiteLanguage::parse, "올바른 언어 태그가 아닙니다. 예: ko, en, en-US"));
    }

    /** The configured language tag, e.g. {@code ko} or {@code en-US}; {@value #DEFAULT} when missing or invalid. */
    @Transactional(readOnly = true)
    public String tag() {
        return setting.get();
    }

    /** Drops the remembered value, so the next call reads the database again. */
    public void evict() {
        setting.evict();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            evict();
        }
    }

    /**
     * A BCP 47 language tag with a two-letter ISO 639-1 language, such as {@code ko}, {@code en-US} or
     * {@code zh-Hant}, in its normal form ({@code EN-us} gives {@code en-US}). Locale-style {@code ko_KR} and
     * names like {@code korean} are not accepted.
     */
    public static Optional<String> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            var locale = new Locale.Builder().setLanguageTag(value.strip()).build();
            if (!ISO_LANGUAGES.contains(locale.getLanguage())) {
                return Optional.empty();
            }
            return Optional.of(locale.toLanguageTag());
        } catch (IllformedLocaleException invalid) {
            return Optional.empty();
        }
    }
}
