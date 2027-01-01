package com.javaboard.service.mail;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Which of the {@link MailProvider}s the mails go through, set on 메일 설정 (사용자 결정 2027-01-01: 둘을 함께 쓰거나
 * 하나만): the one asked first and, if chosen, the one that stands in for it when it fails or its daily limit is
 * reached ({@link MailDispatch}). One without its key on the server is passed over. Until chosen, everything goes
 * through the other SMTP server, as before there was a choice.
 */
@Component
public class MailRoutes implements SiteSettingDefinitions {

    public static final String FIRST_KEY = "mail.first";
    public static final String SECOND_KEY = "mail.second";
    /** {@link #SECOND_KEY} while nothing stands in. */
    public static final String NONE = "none";
    public static final int MAX_DAILY = 1_000_000;
    public static final String INVALID_DAILY = "하루 한도는 0~" + MAX_DAILY + "이어야 합니다(0이면 한도 없음).";
    private static final SiteSettingDefinition.Choice NO_SECOND = new SiteSettingDefinition.Choice(NONE, "쓰지 않음");
    private static final int SUBMISSION_PORT = 587;

    private final MailSettings settings;
    private final MailKeys keys;
    private final CachedSetting<MailProvider> first;
    private final CachedSetting<Optional<MailProvider>> second;
    private final Map<MailProvider, CachedSetting<Integer>> daily = new EnumMap<>(MailProvider.class);

    public MailRoutes(SettingCache cache, MailSettings settings, MailKeys keys) {
        this.settings = settings;
        this.keys = keys;
        this.first = cache.of(FIRST_KEY, MailProvider::of, MailProvider.OTHER);
        this.second = cache.of(SECOND_KEY, value -> Optional.of(MailProvider.of(value)), Optional.empty());
        MailProvider.services().forEach(provider -> daily.put(provider, cache.of(dailyKey(provider),
                value -> SiteSettingDefinition.wholeNumber(value, 0, MAX_DAILY).map(Integer::valueOf), provider.dailyLimit())));
    }

    /** The setting of a service's daily limit (0: none). */
    public static String dailyKey(MailProvider provider) {
        return "mail." + provider.id() + "_daily";
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MAIL;
    }

    @Override
    public String settingsPage() {
        return "/admin/mail";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return Stream.concat(Stream.of(
                SiteSettingDefinition.choice(FIRST_KEY, MailProvider.OTHER.id(), "메일을 먼저 보낼 서비스 (관리자 > 메일 설정 화면에서 수정)", choices()),
                SiteSettingDefinition.choice(SECOND_KEY, NONE, "먼저 쓸 서비스가 안 되거나 하루 한도를 다 썼을 때 대신 보낼 서비스", secondChoices())),
                MailProvider.services().stream().map(provider -> SiteSettingDefinition.number(dailyKey(provider), provider.dailyLimit(),
                        0, MAX_DAILY, provider.label() + "로 하루에 보낼 메일 수. 넘으면 그날은 대신 쓸 서비스로 먼저 보냄 (0이면 한도 없음)", INVALID_DAILY)))
                .toList();
    }

    public static List<SiteSettingDefinition.Choice> choices() {
        return Arrays.stream(MailProvider.values()).map(provider -> new SiteSettingDefinition.Choice(provider.id(), provider.label())).toList();
    }

    public static List<SiteSettingDefinition.Choice> secondChoices() {
        return Stream.concat(choices().stream(), Stream.of(NO_SECOND)).toList();
    }

    public MailProvider first() {
        return first.get();
    }

    /** What stands in; empty for nothing, and for the one that is asked first anyway. */
    public Optional<MailProvider> second() {
        return second.get().filter(provider -> provider != first());
    }

    public List<MailProvider> chosen() {
        return Stream.concat(Stream.of(first()), second().stream()).toList();
    }

    /** How many mails may go through it a day; 0 for no limit. */
    public int dailyLimit(MailProvider provider) {
        return provider.service() ? daily.get(provider).get() : 0;
    }

    /** Mails can go out: one of the chosen ways is complete. Call inside a read-only transaction. */
    public boolean available() {
        return !routes().isEmpty();
    }

    /** It is chosen and complete. */
    boolean ready(MailProvider provider) {
        return routes().stream().anyMatch(route -> route.provider() == provider);
    }

    /** The chosen ways that are complete, the one asked first at the top. */
    List<MailRoute> routes() {
        return chosen().stream().flatMap(provider -> route(provider).stream()).toList();
    }

    private Optional<MailRoute> route(MailProvider provider) {
        if (!provider.service()) {
            return settings.server().map(server -> new MailRoute(provider, server, keys.password(provider)));
        }
        var from = settings.savedFrom();
        var site = settings.savedSiteUrl();
        return !keys.sends(provider) || from.isEmpty() || site.isEmpty() ? Optional.empty()
                : Optional.of(new MailRoute(provider, new MailServer(provider.host(), SUBMISSION_PORT, keys.login(provider),
                        MailSecurity.STARTTLS, from, site), keys.password(provider)));
    }
}
