package com.javaboard.service.settings;

import com.javaboard.repository.settings.SiteSettingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Period;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/**
 * Makes every feature's {@link CachedSetting}s and empties the ones of a setting once it is saved
 * ({@link SiteSettingChangedEvent}), so a settings class only names its settings: it needs no listener of its own.
 * A number or true/false setting is read from the same declaration that seeds and checks it ({@link NumberSetting},
 * {@link #flag(SiteSettingDefinition)}), so its default and range are written once. A value is kept for
 * {@code javaboard.settings.cache-ttl} (default 60 seconds): a save empties it at once on this server, so the time only
 * matters to the other servers of a site that runs several.
 */
@Component
public class SettingCache {

    private final SiteSettingRepository repository;
    private final Duration ttl;
    private final Map<String, List<CachedSetting<?>>> byKey = new ConcurrentHashMap<>();

    public SettingCache(SiteSettingRepository repository, @Value("${javaboard.settings.cache-ttl:60s}") Duration ttl) {
        this.repository = repository;
        this.ttl = ttl;
    }

    /** A setting read with {@code parser}; a missing value, or one the parser rejects, gives {@code fallback}. */
    public <T> CachedSetting<T> of(String key, Function<String, Optional<T>> parser, T fallback) {
        return of(key, parser, fallback, ttl);
    }

    /** A whole number in its declared range: a missing or non-numeric value gives its default, others are clamped. */
    public CachedSetting<Integer> number(NumberSetting setting) {
        return number(setting, ttl);
    }

    /** A number with one decimal place in its declared range, read like {@link #number(NumberSetting)}. */
    public CachedSetting<BigDecimal> decimal(DecimalSetting setting) {
        return of(setting.key(), value -> Optional.of(setting.read(value)), setting.defaultValue());
    }

    /** Days, months or years in the declared range, read like {@link #number(NumberSetting)}. */
    public CachedSetting<Period> period(PeriodSetting setting) {
        return of(setting.key(), value -> Optional.of(setting.read(value)), setting.defaultValue());
    }

    /** A true/false setting ({@link SiteSettingDefinition#bool}); a missing value gives its declared default. */
    public CachedSetting<Boolean> flag(SiteSettingDefinition definition) {
        return flag(definition, ttl);
    }

    /** Text, stripped ({@link SiteSettingDefinition#text}); a missing or blank value gives its declared default. */
    public CachedSetting<String> text(SiteSettingDefinition definition) {
        return text(definition, ttl);
    }

    /** A setting read with {@code parser}; a missing value, or one the parser rejects, gives {@code fallback}. */
    public <T> CachedSetting<T> of(String key, Function<String, Optional<T>> parser, T fallback, Duration ttl) {
        var setting = new CachedSetting<>(repository, key, parser, fallback, ttl);
        byKey.computeIfAbsent(key, ignored -> new CopyOnWriteArrayList<>()).add(setting);
        return setting;
    }

    /** A whole number in its declared range: a missing or non-numeric value gives its default, others are clamped. */
    public CachedSetting<Integer> number(NumberSetting setting, Duration ttl) {
        return of(setting.key(), value -> Optional.of(setting.read(value)), setting.defaultValue(), ttl);
    }

    /** A true/false setting ({@link SiteSettingDefinition#bool}); a missing value gives its declared default. */
    public CachedSetting<Boolean> flag(SiteSettingDefinition definition, Duration ttl) {
        return of(definition.key(), value -> Optional.of(Boolean.parseBoolean(value.strip())),
                Boolean.parseBoolean(definition.defaultValue()), ttl);
    }

    /** Text, stripped ({@link SiteSettingDefinition#text}); a missing or blank value gives its declared default. */
    public CachedSetting<String> text(SiteSettingDefinition definition, Duration ttl) {
        return of(definition.key(),
                value -> Optional.ofNullable(value).map(String::strip).filter(text -> !text.isEmpty()),
                definition.defaultValue(), ttl);
    }

    /** The settings made for this key (one per reader; tests compare them with the declarations). */
    List<CachedSetting<?>> settings(String key) {
        return byKey.getOrDefault(key, List.of());
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onSaved(SiteSettingChangedEvent event) {
        byKey.getOrDefault(event.key(), List.of()).forEach(CachedSetting::evict);
    }
}
