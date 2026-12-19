package com.javaboard.security.social;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Which SNS providers administrators allow: one setting {@code social.<id>.enabled} per {@link SocialProvider} bean,
 * edited on the admin settings screen (true/false) and on by default, so a provider with credentials stays offered
 * until it is turned off. A provider is offered only when it is both configured (credentials in {@code .env}) and
 * allowed here. Each value is kept in memory for {@code javaboard.social.settings-cache-ttl} (default 60s) and
 * dropped as soon as it is saved ({@link SiteSettingChangedEvent}).
 */
@Component
public class SocialLoginSettings implements SiteSettingDefinitions {

    private static final boolean DEFAULT = true;

    private final Map<String, SiteSettingDefinition> definitions;
    private final Map<String, CachedSetting<Boolean>> settings;

    public SocialLoginSettings(List<SocialProvider> providers, SiteSettingRepository repository,
                               @Value("${javaboard.social.settings-cache-ttl:60s}") Duration cacheTtl) {
        this.definitions = providers.stream().collect(Collectors.toUnmodifiableMap(SocialProvider::id,
                provider -> SiteSettingDefinition.bool(key(provider.id()), DEFAULT,
                        provider.label() + " 로그인·가입 사용 여부 (.env에 키가 있어야 버튼이 나옴)")));
        this.settings = definitions.values().stream().collect(Collectors.toUnmodifiableMap(SiteSettingDefinition::key,
                definition -> new CachedSetting<>(repository, definition.key(),
                        value -> definition.normalize(value).map(Boolean::parseBoolean), DEFAULT, cacheTtl)));
    }

    /** The setting key for a provider id, e.g. {@code social.naver.enabled}. */
    public static String key(String providerId) {
        return "social." + providerId + ".enabled";
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LOGIN;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.copyOf(definitions.values());
    }

    /** Whether administrators allow the provider; an unknown provider is never allowed. */
    @Transactional(readOnly = true)
    public boolean allows(String providerId) {
        var setting = settings.get(key(providerId));
        return setting != null && setting.get();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        var setting = settings.get(event.key());
        if (setting != null) {
            setting.evict();
        }
    }
}
