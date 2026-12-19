package com.javaboard.security.turnstile;

import com.javaboard.service.settings.SettingGroups;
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
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The Cloudflare Turnstile settings, edited on the bot block screen: on/off, the site key, the secret key (a
 * {@code SECRET} setting, never shown again), where to check ({@link TurnstilePlace}), how long a pass lasts and the
 * User-Agents let through the site-wide check (search engines), and what happens when Cloudflare cannot answer: the
 * places that then let visitors through with a short pass ({@value #FAIL_OPEN_PLACES_KEY}, for
 * {@value #FAIL_OPEN_MINUTES_KEY} minutes); the other places ask them to try again later. It is active only when switched on with both keys and
 * not turned off on the server ({@code JAVABOARD_TURNSTILE_DISABLED}, for when a wrong key locks administrators out).
 */
@Component
public class TurnstileSettings implements SiteSettingDefinitions {

    public static final String ENABLED_KEY = "turnstile.enabled";
    public static final String SITE_KEY_KEY = "turnstile.site_key";
    public static final String SECRET_KEY_KEY = "turnstile.secret_key";
    public static final String PLACES_KEY = "turnstile.places";
    public static final String PASS_HOURS_KEY = "turnstile.pass_hours";
    public static final String EXEMPT_AGENTS_KEY = "turnstile.exempt_agents";
    public static final String FAIL_OPEN_PLACES_KEY = "turnstile.fail_open_places";
    public static final String FAIL_OPEN_MINUTES_KEY = "turnstile.fail_open_minutes";
    public static final int MIN_HOURS = 1;
    public static final int MAX_HOURS = 720;
    public static final int DEFAULT_HOURS = 24;
    public static final int MIN_FAIL_OPEN_MINUTES = 1;
    public static final int MAX_FAIL_OPEN_MINUTES = 180;
    public static final int DEFAULT_FAIL_OPEN_MINUTES = 10;
    public static final int MAX_KEY_LENGTH = 200;
    public static final int MAX_AGENTS = 50;
    public static final int MAX_AGENT_LENGTH = 100;
    static final String DEFAULT_PLACES = "REGISTER,LOGIN,FIND_ACCOUNT";
    /** Sign-up and administrator sign-in are not let through while Cloudflare cannot answer. */
    static final String DEFAULT_FAIL_OPEN_PLACES = "SITE,LOGIN,FIND_ACCOUNT,WRITE";
    static final String DEFAULT_AGENTS = "Googlebot\nbingbot\nYeti\nDaumoa\nDuckDuckBot";
    public static final String INVALID_HOURS = "다시 확인할 시간은 " + MIN_HOURS + "~" + MAX_HOURS + "시간이어야 합니다.";
    public static final String INVALID_FAIL_OPEN_MINUTES = "장애 때 통과를 유지할 시간은 " + MIN_FAIL_OPEN_MINUTES + "~"
            + MAX_FAIL_OPEN_MINUTES + "분이어야 합니다.";
    public static final String INVALID_AGENTS = "확인 없이 통과할 User-Agent는 한 줄에 하나씩, " + MAX_AGENT_LENGTH + "자 이내로 "
            + MAX_AGENTS + "개까지 입력하세요.";
    public static final String INVALID_KEY = "키는 " + MAX_KEY_LENGTH + "자 이내의 영문·숫자·기호여야 합니다.";

    private final boolean disabledOnServer;
    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<String> siteKey;
    private final CachedSetting<String> secretKey;
    private final CachedSetting<Set<TurnstilePlace>> places;
    private final CachedSetting<Integer> passHours;
    private final CachedSetting<List<String>> exemptAgents;
    private final CachedSetting<Set<TurnstilePlace>> failOpenPlaces;
    private final CachedSetting<Integer> failOpenMinutes;
    private final Map<String, CachedSetting<?>> byKey;

    public TurnstileSettings(SiteSettingRepository repository,
                             @Value("${javaboard.turnstile.disabled:false}") boolean disabledOnServer,
                             @Value("${javaboard.turnstile.cache-ttl:30s}") Duration ttl) {
        this.disabledOnServer = disabledOnServer;
        this.enabled = new CachedSetting<>(repository, ENABLED_KEY, value -> Optional.of(Boolean.parseBoolean(value)), false, ttl);
        this.siteKey = new CachedSetting<>(repository, SITE_KEY_KEY, TurnstileSettings::key, "", ttl);
        this.secretKey = new CachedSetting<>(repository, SECRET_KEY_KEY, TurnstileSettings::key, "", ttl);
        this.places = new CachedSetting<>(repository, PLACES_KEY, value -> Optional.of(parsePlaces(value)),
                parsePlaces(DEFAULT_PLACES), ttl);
        this.passHours = new CachedSetting<>(repository, PASS_HOURS_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, MIN_HOURS, MAX_HOURS, DEFAULT_HOURS)),
                DEFAULT_HOURS, ttl);
        this.exemptAgents = new CachedSetting<>(repository, EXEMPT_AGENTS_KEY, TurnstileSettings::parseAgents,
                parseAgents(DEFAULT_AGENTS).orElseThrow(), ttl);
        this.failOpenPlaces = new CachedSetting<>(repository, FAIL_OPEN_PLACES_KEY, value -> Optional.of(parsePlaces(value)),
                parsePlaces(DEFAULT_FAIL_OPEN_PLACES), ttl);
        this.failOpenMinutes = new CachedSetting<>(repository, FAIL_OPEN_MINUTES_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, MIN_FAIL_OPEN_MINUTES, MAX_FAIL_OPEN_MINUTES,
                        DEFAULT_FAIL_OPEN_MINUTES)), DEFAULT_FAIL_OPEN_MINUTES, ttl);
        this.byKey = Map.of(ENABLED_KEY, enabled, SITE_KEY_KEY, siteKey, SECRET_KEY_KEY, secretKey, PLACES_KEY, places,
                PASS_HOURS_KEY, passHours, EXEMPT_AGENTS_KEY, exemptAgents, FAIL_OPEN_PLACES_KEY, failOpenPlaces,
                FAIL_OPEN_MINUTES_KEY, failOpenMinutes);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOT;
    }

    @Override
    public String settingsPage() {
        return "/admin/bot-block";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                SiteSettingDefinition.bool(ENABLED_KEY, false, "Cloudflare Turnstile 사용 (관리자 > 봇 차단 화면에서 수정)"),
                new SiteSettingDefinition(SITE_KEY_KEY, "STRING", "", "Cloudflare Turnstile 사이트 키",
                        TurnstileSettings::key, INVALID_KEY),
                SiteSettingDefinition.secret(SECRET_KEY_KEY, "Cloudflare Turnstile 비밀 키 (저장 후 다시 보이지 않음)",
                        TurnstileSettings::key, INVALID_KEY),
                new SiteSettingDefinition(PLACES_KEY, "STRING", DEFAULT_PLACES,
                        "Cloudflare Turnstile로 확인할 곳 (SITE, REGISTER, LOGIN, ADMIN_LOGIN, WRITE를 쉼표로)",
                        value -> Optional.of(joinPlaces(parsePlaces(value))), null),
                SiteSettingDefinition.number(PASS_HOURS_KEY, DEFAULT_HOURS, MIN_HOURS, MAX_HOURS,
                        "Cloudflare Turnstile을 통과한 IP+브라우저를 다시 확인할 시간(시간)", INVALID_HOURS),
                new SiteSettingDefinition(EXEMPT_AGENTS_KEY, "STRING", DEFAULT_AGENTS,
                        "사이트 첫 방문 확인 없이 통과할 User-Agent (한 줄에 하나, 포함되면 통과, 검색 엔진용)",
                        value -> parseAgents(value).map(SettingLines::join), INVALID_AGENTS),
                new SiteSettingDefinition(FAIL_OPEN_PLACES_KEY, "STRING", DEFAULT_FAIL_OPEN_PLACES,
                        "Cloudflare가 응답하지 않을 때 짧게 통과시킬 곳 (나머지는 잠시 후 다시 시도 안내, 쉼표로)",
                        value -> Optional.of(joinPlaces(parsePlaces(value))), null),
                SiteSettingDefinition.number(FAIL_OPEN_MINUTES_KEY, DEFAULT_FAIL_OPEN_MINUTES, MIN_FAIL_OPEN_MINUTES,
                        MAX_FAIL_OPEN_MINUTES, "Cloudflare 장애 때 준 통과를 다시 확인할 시간(분)", INVALID_FAIL_OPEN_MINUTES));
    }

    /** Switched on with both keys, and not turned off on the server. */
    public boolean active() {
        return !disabledOnServer && enabled.get() && !siteKey.get().isEmpty() && !secretKey.get().isEmpty();
    }

    public boolean disabledOnServer() {
        return disabledOnServer;
    }

    public boolean enabled() {
        return enabled.get();
    }

    public String siteKey() {
        return siteKey.get();
    }

    public String secretKey() {
        return secretKey.get();
    }

    /** Whether a secret key is saved (its value never leaves the server). */
    public boolean hasSecretKey() {
        return !secretKey.get().isEmpty();
    }

    public Set<TurnstilePlace> places() {
        return places.get();
    }

    public int passHours() {
        return passHours.get();
    }

    /** The places that let visitors through with a short pass while Cloudflare cannot answer. */
    public Set<TurnstilePlace> failOpenPlaces() {
        return failOpenPlaces.get();
    }

    public int failOpenMinutes() {
        return failOpenMinutes.get();
    }

    public List<String> exemptAgents() {
        return exemptAgents.get();
    }

    /** Whether this User-Agent is let through the site-wide check (it contains one of the rules, ignoring case). */
    public boolean exempt(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return false;
        }
        var lower = userAgent.toLowerCase(Locale.ROOT);
        return exemptAgents().stream().anyMatch(rule -> lower.contains(rule.toLowerCase(Locale.ROOT)));
    }

    /** A key as stored: trimmed, printable ASCII without spaces, at most {@value #MAX_KEY_LENGTH} characters. */
    public static Optional<String> key(String value) {
        var key = value == null ? "" : value.strip();
        return key.length() <= MAX_KEY_LENGTH && key.chars().allMatch(c -> c > ' ' && c < 127)
                ? Optional.of(key) : Optional.empty();
    }

    /** The places named in a comma list; unknown names are dropped. */
    public static Set<TurnstilePlace> parsePlaces(String value) {
        var names = Arrays.stream((value == null ? "" : value).split(",")).map(String::strip)
                .map(name -> name.toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
        var found = EnumSet.noneOf(TurnstilePlace.class);
        for (var place : TurnstilePlace.values()) {
            if (names.contains(place.name())) {
                found.add(place);
            }
        }
        return found;
    }

    public static String joinPlaces(Set<TurnstilePlace> places) {
        return places.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
    }

    public static Optional<List<String>> parseAgents(String value) {
        return SettingLines.parse(value, MAX_AGENTS, MAX_AGENT_LENGTH, Function.identity());
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        var setting = byKey.get(event.key());
        if (setting != null) {
            setting.evict();
        }
    }
}
