package com.javaboard.service.block;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingLines;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Whether other sites may show this site's images on their pages (hotlinking): site setting {@value #ENABLED_KEY}
 * (default on: they may not) and {@value #ALLOWED_KEY}, the sites still allowed, one host per line (a host also allows
 * its subdomains). Read through a short cache, emptied when saved. Used by {@code security/HotlinkFilter}.
 */
@Component
public class HotlinkRules implements SiteSettingDefinitions {

    public static final String ENABLED_KEY = "image.hotlink_block";
    public static final String ALLOWED_KEY = "image.hotlink_allowed_hosts";
    static final int MAX_HOSTS = 100;
    static final int MAX_LENGTH = 253;
    static final String INVALID = "허용할 사이트는 한 줄에 하나씩 example.com처럼 주소(호스트)만 " + MAX_HOSTS + "개까지 입력하세요.";
    private static final Pattern HOST = Pattern.compile("^(?=.{1,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)*$");

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<List<String>> allowed;

    public HotlinkRules(SiteSettingRepository repository,
                        @Value("${javaboard.hotlink.cache-ttl:30s}") Duration cacheTtl) {
        this.enabled = new CachedSetting<>(repository, ENABLED_KEY, value -> Optional.of(Boolean.parseBoolean(value)),
                true, cacheTtl);
        this.allowed = new CachedSetting<>(repository, ALLOWED_KEY, HotlinkRules::parse, List.of(), cacheTtl);
    }

    /** The hosts of a typed list, lower case, without a scheme, path or "www." mistakes; empty when one is not a host. */
    public static Optional<List<String>> parse(String value) {
        return SettingLines.parse(value, MAX_HOSTS, MAX_LENGTH, host -> host.toLowerCase(Locale.ROOT))
                .map(hosts -> hosts.stream().map(host -> host.toLowerCase(Locale.ROOT)).toList())
                .filter(hosts -> hosts.stream().allMatch(host -> HOST.matcher(host).matches()));
    }

    @Override
    public String settingGroup() {
        return "사이트";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                SiteSettingDefinition.bool(ENABLED_KEY, true,
                        "외부 사이트 이미지 차단: 다른 사이트가 이 사이트의 이미지를 자기 화면에 붙여 쓰는 것(핫링크)을 막음. "
                                + "주소를 직접 열기, 링크 미리보기(카카오톡 등), 앱은 막지 않음"),
                new SiteSettingDefinition(ALLOWED_KEY, "STRING", "",
                        "외부 사이트 이미지 차단의 예외: 이미지를 붙여 써도 되는 사이트 (한 줄에 하나, 예: example.com — 하위 도메인 포함)",
                        value -> parse(value).map(SettingLines::join), INVALID));
    }

    public boolean enabled() {
        return enabled.get();
    }

    public List<String> allowedHosts() {
        return allowed.get();
    }

    /** Whether {@code host} is an allowed site or under one. */
    public boolean allows(String host) {
        if (host == null) {
            return false;
        }
        var lower = host.toLowerCase(Locale.ROOT);
        return allowedHosts().stream().anyMatch(allowed -> lower.equals(allowed) || lower.endsWith("." + allowed));
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (ENABLED_KEY.equals(event.key())) {
            enabled.evict();
        } else if (ALLOWED_KEY.equals(event.key())) {
            allowed.evict();
        }
    }
}
