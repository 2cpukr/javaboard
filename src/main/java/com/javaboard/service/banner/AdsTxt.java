package com.javaboard.service.banner;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The texts served at {@code /ads.txt} (setting {@value #KEY}) and {@code /app-ads.txt} ({@value #APP_KEY}), changed on
 * the settings screen: which advertising accounts may sell the ad space of this site and of its app, as AdSense and
 * AdMob give them to the owner. Empty: the address has no page. A line an advertising system could not read is refused,
 * since the ads would stop without a word on this site.
 */
@Component
public class AdsTxt implements SiteSettingDefinitions {

    public static final String KEY = "banner.ads_txt";
    public static final String APP_KEY = "banner.app_ads_txt";
    static final int MAX_LENGTH = 10_000;
    static final String INVALID = ("한 줄에 하나씩 \"google.com, pub-숫자, DIRECT, f08c47fec0942fa0\" 모양으로 넣으세요. "
            + "게시자 ID는 ca- 없이 pub-로 시작합니다(%,d자까지).").formatted(MAX_LENGTH);
    /** A seller (advertising system, account, DIRECT or RESELLER, the system's id), a variable, a comment or nothing. */
    private static final Pattern LINE = Pattern.compile(
            "(?:(?!google\\.com\\s*,(?!\\s*pub-\\d+\\s*,))[a-z0-9-]+(?:\\.[a-z0-9-]+)+\\s*,\\s*[^,\\s#<>]+\\s*,\\s*(?:DIRECT|RESELLER)(?:\\s*,\\s*[a-z0-9]+)?"
                    + "|(?:CONTACT|SUBDOMAIN|OWNERDOMAIN|MANAGERDOMAIN|INVENTORYPARTNERDOMAIN)\\s*=[^#<>]+)?\\s*(?:#.*)?",
            Pattern.CASE_INSENSITIVE);

    private final CachedSetting<String> site;
    private final CachedSetting<String> app;

    public AdsTxt(SettingCache cache) {
        this.site = cache.of(KEY, AdsTxt::normalize, "");
        this.app = cache.of(APP_KEY, AdsTxt::normalize, "");
    }

    /** Lines without spaces around them; empty when one is not a line of ads.txt or the text is too long. */
    static Optional<String> normalize(String value) {
        var text = (value == null ? "" : value).lines().map(String::strip).collect(Collectors.joining("\n")).strip();
        return Optional.of(text).filter(lines -> lines.length() <= MAX_LENGTH
                && lines.lines().allMatch(line -> LINE.matcher(line).matches()));
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BANNER;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", "",
                "/ads.txt 내용. 이 사이트의 광고를 팔 수 있는 광고 계정을 알리는 글로, 애드센스가 준 한 줄을 그대로 붙여 넣음"
                        + "(예: google.com, pub-0000000000000000, DIRECT, f08c47fec0942fa0). 비우면 /ads.txt가 없음",
                AdsTxt::normalize, INVALID),
                new SiteSettingDefinition(APP_KEY, "STRING", "",
                        "/app-ads.txt 내용. 이 사이트 앱의 광고를 팔 수 있는 광고 계정을 알리는 글로, 애드몹이 준 한 줄을 그대로 붙여 넣음"
                                + "(모양은 banner.ads_txt와 같음). 비우면 /app-ads.txt가 없음",
                        AdsTxt::normalize, INVALID));
    }

    /** What {@code /ads.txt} says, or an empty string when the site has none. */
    @Transactional(readOnly = true)
    public String site() {
        return site.get();
    }

    /** What {@code /app-ads.txt} says, or an empty string when the site has none. */
    @Transactional(readOnly = true)
    public String app() {
        return app.get();
    }
}
