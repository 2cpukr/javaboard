package com.javaboard.service.settings;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.common.KeptValue;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Function;

/**
 * One {@code site_settings} value read straight from the repository and kept in memory for a while. A missing value,
 * or one the parser rejects, gives the fallback. When it cannot be read the last value stays ({@link KeptValue}).
 * A zero TTL reads the database every time (tests use that).
 */
public final class CachedSetting<T> {

    private final SiteSettingRepository repository;
    private final String key;
    private final Function<String, Optional<T>> parser;
    private final T fallback;
    private final KeptValue<T> kept;

    public CachedSetting(SiteSettingRepository repository, String key, Function<String, Optional<T>> parser, T fallback,
                  Duration ttl) {
        this.repository = repository;
        this.key = key;
        this.parser = parser;
        this.fallback = fallback;
        this.kept = new KeptValue<>(ttl);
    }

    /** Call inside a read-only transaction. */
    public T get() {
        return kept.get(Instant.now(),
                () -> repository.findById(key).map(SiteSetting::getSettingValue).flatMap(parser).orElse(fallback));
    }

    public String key() {
        return key;
    }

    /** The value of a missing or rejected setting ({@code SettingDefaultsTest} checks it against the declared default). */
    T fallback() {
        return fallback;
    }

    /** Reads a stored value the way {@link #get()} does, without the fallback. */
    Optional<T> parse(String value) {
        return parser.apply(value);
    }

    /** Drops the remembered value, so the next call reads the database again. */
    public void evict() {
        kept.clear();
    }
}
