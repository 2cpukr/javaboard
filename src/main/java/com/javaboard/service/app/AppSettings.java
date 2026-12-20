package com.javaboard.service.app;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.dto.app.AppInfoView;
import com.javaboard.dto.app.AppSocialProviderView;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.security.PasswordRevealSetting;
import com.javaboard.service.mail.MailSettings;
import com.javaboard.service.minigame.MiniGames;
import com.javaboard.service.policy.PolicyDocuments;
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
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The member app's settings ({@code app.*}), one group "앱" on the settings screen: how long a sign-in lasts, the
 * oldest version that may still connect, a maintenance notice and the store links. Read through a short cache
 * ({@code javaboard.app.settings-cache-ttl}); a saved value applies at once on the server that saved it.
 */
@Component
public class AppSettings implements SiteSettingDefinitions {

    public static final String ACCESS_MINUTES_KEY = "app.access_token_minutes";
    public static final String KEEP_DAYS_KEY = "app.login_keep_days";
    public static final String MIN_VERSION_KEY = "app.min_version";
    public static final String LATEST_VERSION_KEY = "app.latest_version";
    public static final String MAINTENANCE_KEY = "app.maintenance";
    public static final String MAINTENANCE_MESSAGE_KEY = "app.maintenance_message";
    public static final String ANDROID_STORE_KEY = "app.android_store_url";
    public static final String IOS_STORE_KEY = "app.ios_store_url";
    public static final String SIGN_IN_CALLBACK_KEY = "app.sign_in_callback";

    /** Where the app's browser goes when an SNS sign-in ends: the app's own address scheme. */
    static final String DEFAULT_SIGN_IN_CALLBACK = "javaboard://auth";
    private static final Pattern CALLBACK = Pattern.compile("[a-z][a-z0-9+.-]*://[^\\s?#]+");
    /** Plain http would carry the code in the clear; the others are not app addresses. */
    private static final Set<String> UNSAFE_SCHEMES = Set.of("http", "javascript", "data", "file", "vbscript", "blob");

    /** A post's web address after the site address, for sharing (Open Graph preview). */
    static final String SHARE_PATH = "/boards/{code}/{id}";

    static final String DEFAULT_MAINTENANCE_MESSAGE = "서비스 점검 중입니다. 잠시 후 다시 이용해 주세요.";

    /** What the app reads at start and when a request is refused. */
    public record Current(Duration accessTokenLifetime, Duration loginKeep, Optional<AppVersion> minVersion,
                          Optional<AppVersion> latestVersion, boolean maintenance, String maintenanceMessage,
                          String androidStoreUrl, String iosStoreUrl, String signInCallback) {
    }

    private final Map<String, CachedSetting<String>> values;
    private final PasswordRevealSetting passwordReveal;
    private final MailSettings mail;
    private final MiniGames miniGames;

    public AppSettings(SiteSettingRepository repository, MailSettings mail, PasswordRevealSetting passwordReveal,
                       MiniGames miniGames, @Value("${javaboard.app.settings-cache-ttl:30s}") Duration cacheTtl) {
        this.mail = mail;
        this.passwordReveal = passwordReveal;
        this.miniGames = miniGames;
        this.values = Stream.of(ACCESS_MINUTES_KEY, KEEP_DAYS_KEY, MIN_VERSION_KEY, LATEST_VERSION_KEY, MAINTENANCE_KEY,
                        MAINTENANCE_MESSAGE_KEY, ANDROID_STORE_KEY, IOS_STORE_KEY, SIGN_IN_CALLBACK_KEY)
                .collect(Collectors.toMap(Function.identity(),
                        key -> new CachedSetting<>(repository, key, Optional::ofNullable, "", cacheTtl)));
    }

    @Override
    public String settingGroup() {
        return SettingGroups.APP;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                SiteSettingDefinition.number(KEEP_DAYS_KEY, 30, 1, 365,
                        "앱 로그인 유지 기간(일, 1~365): 이 기간 동안 앱을 쓰지 않으면 다시 로그인합니다. 앱을 쓸 때마다 다시 이 기간만큼 늘어납니다",
                        "앱 로그인 유지 기간은 1~365 사이의 정수여야 합니다."),
                SiteSettingDefinition.number(ACCESS_MINUTES_KEY, 30, 5, 1440,
                        "앱 접근 토큰 유효 시간(분, 5~1440): 지나면 앱이 로그인 유지 토큰으로 자동으로 새로 받습니다",
                        "앱 접근 토큰 유효 시간은 5~1440 사이의 정수여야 합니다."),
                version(MIN_VERSION_KEY, "앱 최소 버전(예: 1.2.0): 이보다 낮은 버전은 업데이트해야 쓸 수 있습니다. 비우면 제한 없음"),
                version(LATEST_VERSION_KEY, "앱 최신 버전(예: 1.3.0): 이보다 낮으면 앱이 업데이트를 권합니다. 비우면 안내 없음"),
                SiteSettingDefinition.bool(MAINTENANCE_KEY, false, "앱 점검 중: 켜면 앱에 점검 안내를 보여 주고 다른 기능은 쓰지 못합니다"),
                SiteSettingDefinition.text(MAINTENANCE_MESSAGE_KEY, DEFAULT_MAINTENANCE_MESSAGE, "앱 점검 안내문"),
                SiteSettingDefinition.text(ANDROID_STORE_KEY, "", "안드로이드 앱 업데이트 주소(Play 스토어)"),
                SiteSettingDefinition.text(IOS_STORE_KEY, "", "iOS 앱 업데이트 주소(App Store)"),
                new SiteSettingDefinition(SIGN_IN_CALLBACK_KEY, "STRING", DEFAULT_SIGN_IN_CALLBACK,
                        "앱 SNS 로그인 돌아갈 주소(예: javaboard://auth): SNS 로그인을 마친 브라우저가 이 주소로 앱을 엽니다. 앱에 등록한 주소와 같아야 합니다",
                        AppSettings::normalizeCallback, "돌아갈 주소는 javaboard://auth처럼 앱 주소(또는 https 주소) 형식이어야 하고 ?와 #는 쓸 수 없습니다."));
    }

    private static SiteSettingDefinition version(String key, String description) {
        return new SiteSettingDefinition(key, "STRING", "", description, AppVersion::normalizeSetting,
                "버전은 1.2.0처럼 숫자와 점으로 입력하거나 비워 두세요.");
    }

    @Transactional(readOnly = true)
    public Current current() {
        var message = text(MAINTENANCE_MESSAGE_KEY);
        return new Current(Duration.ofMinutes(number(ACCESS_MINUTES_KEY, 5, 1440, 30)),
                Duration.ofDays(number(KEEP_DAYS_KEY, 1, 365, 30)),
                AppVersion.parse(text(MIN_VERSION_KEY)), AppVersion.parse(text(LATEST_VERSION_KEY)),
                "true".equalsIgnoreCase(text(MAINTENANCE_KEY).strip()),
                message.isBlank() ? DEFAULT_MAINTENANCE_MESSAGE : message,
                text(ANDROID_STORE_KEY).strip(), text(IOS_STORE_KEY).strip(),
                normalizeCallback(text(SIGN_IN_CALLBACK_KEY)).filter(callback -> !callback.isEmpty())
                        .orElse(DEFAULT_SIGN_IN_CALLBACK));
    }

    /**
     * What the app reads at start; {@code appVersion} is the version it says it is (may be missing), the SNS list and
     * whether account recovery works and the text length limits come from their own modules.
     */
    @Transactional(readOnly = true)
    public AppInfoView info(String appVersion, List<AppSocialProviderView> socialProviders, boolean accountRecovery,
                            AppTextLimits.Limits textLimits) {
        var current = current();
        var version = AppVersion.parse(appVersion);
        return new AppInfoView(current.minVersion().map(AppVersion::toString).orElse(null),
                current.latestVersion().map(AppVersion::toString).orElse(null),
                AppVersion.olderThan(version, current.minVersion()), AppVersion.olderThan(version, current.latestVersion()),
                current.maintenance(), current.maintenance() ? current.maintenanceMessage() : null,
                current.androidStoreUrl(), current.iosStoreUrl(),
                "/policies/" + PolicyDocuments.TERMS, "/policies/" + PolicyDocuments.PRIVACY,
                List.copyOf(socialProviders), current.signInCallback(), accountRecovery, textLimits.content(),
                textLimits.comment(), textLimits.message(), textLimits.searchWord(),
                mail.siteUrl().isBlank() ? null : mail.siteUrl(), SHARE_PATH, passwordReveal.enabled(), textLimits.nickname(),
                miniGames.anyEnabled());
    }

    /** An app address ({@code scheme://path}, no query or fragment); blank means the default. */
    static Optional<String> normalizeCallback(String value) {
        if (value == null || value.isBlank()) {
            return Optional.of("");
        }
        var stripped = value.strip();
        var scheme = stripped.substring(0, Math.max(stripped.indexOf(':'), 0));
        return CALLBACK.matcher(stripped).matches() && !UNSAFE_SCHEMES.contains(scheme)
                ? Optional.of(stripped) : Optional.empty();
    }

    private String text(String key) {
        return values.get(key).get();
    }

    private int number(String key, int min, int max, int fallback) {
        return SiteSettingDefinition.clampedNumber(text(key), min, max, fallback);
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        var value = values.get(event.key());
        if (value != null) {
            value.evict();
        }
    }
}
