package com.javaboard.service.block;

import com.javaboard.dto.block.TurnstileRequest;
import com.javaboard.dto.block.TurnstileView;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.turnstile.TurnstilePlace;
import com.javaboard.security.turnstile.TurnstileSettings;
import com.javaboard.service.settings.SettingLines;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SettingChanges;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The Cloudflare Turnstile part of the bot block screen (menu {@value BotBlockAdminService#MENU}). Each changed value
 * is saved through {@link SiteSettingService} (audited as {@code SITE_SETTING_UPDATE} with its key, never the value);
 * an empty secret key keeps the saved one, and the outage settings left out keep theirs. Switching it on needs both keys.
 */
@Service
public class TurnstileAdminService {

    public static final String KEYS_NEEDED = "사용하려면 사이트 키와 비밀 키를 입력하세요.";
    public static final String UNKNOWN_PLACE = "확인할 곳을 다시 고르세요.";

    private final TurnstileSettings settings;
    private final SettingChanges changes;

    public TurnstileAdminService(TurnstileSettings settings, SettingChanges changes) {
        this.settings = settings;
        this.changes = changes;
    }

    @Transactional(readOnly = true)
    public TurnstileView view() {
        return view(settings.enabled(), settings.siteKey(), settings.hasSecretKey(), settings.places(),
                settings.passHours(), SettingLines.join(settings.exemptAgents()), settings.failOpenPlaces(),
                settings.failOpenMinutes(), settings.siteWhenBusy());
    }

    @Transactional
    public TurnstileView update(TurnstileRequest request) {
        var siteKey = TurnstileSettings.key(request.siteKey()).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, "siteKey", TurnstileSettings.INVALID_KEY));
        var secret = request.secretKey() == null || request.secretKey().isBlank()
                || request.secretKey().equals(SiteSettingDefinition.SECRET_MASK) ? "" : request.secretKey();
        var newSecret = TurnstileSettings.key(secret).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, "secretKey", TurnstileSettings.INVALID_KEY));
        var places = places(request.places());
        var failOpen = request.failOpenPlaces() == null ? settings.failOpenPlaces() : places(request.failOpenPlaces());
        int failOpenMinutes = request.failOpenMinutes() == null ? settings.failOpenMinutes() : request.failOpenMinutes();
        boolean siteWhenBusy = request.siteWhenBusy() == null ? settings.siteWhenBusy() : request.siteWhenBusy();
        if (failOpenMinutes < TurnstileSettings.MIN_FAIL_OPEN_MINUTES || failOpenMinutes > TurnstileSettings.MAX_FAIL_OPEN_MINUTES) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "failOpenMinutes", TurnstileSettings.INVALID_FAIL_OPEN_MINUTES);
        }
        if (request.passHours() < TurnstileSettings.MIN_HOURS || request.passHours() > TurnstileSettings.MAX_HOURS) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "passHours", TurnstileSettings.INVALID_HOURS);
        }
        var agents = TurnstileSettings.parseAgents(request.exemptAgents()).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, "exemptAgents", TurnstileSettings.INVALID_AGENTS));
        boolean hasSecret = !newSecret.isEmpty() || settings.hasSecretKey();
        if (request.enabled() && (siteKey.isEmpty() || !hasSecret)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "enabled", KEYS_NEEDED);
        }
        changes.saveIfChanged(TurnstileSettings.SITE_KEY_KEY, settings.siteKey(), siteKey);
        if (!newSecret.isEmpty()) {
            changes.save(TurnstileSettings.SECRET_KEY_KEY, newSecret);
        }
        changes.saveIfChanged(TurnstileSettings.PLACES_KEY, TurnstileSettings.joinPlaces(settings.places()),
                TurnstileSettings.joinPlaces(places));
        changes.saveIfChanged(TurnstileSettings.SITE_WHEN_BUSY_KEY, String.valueOf(settings.siteWhenBusy()),
                String.valueOf(siteWhenBusy));
        changes.saveIfChanged(TurnstileSettings.PASS_HOURS_KEY, String.valueOf(settings.passHours()),
                String.valueOf(request.passHours()));
        changes.saveIfChanged(TurnstileSettings.EXEMPT_AGENTS_KEY, SettingLines.join(settings.exemptAgents()),
                SettingLines.join(agents));
        changes.saveIfChanged(TurnstileSettings.FAIL_OPEN_PLACES_KEY, TurnstileSettings.joinPlaces(settings.failOpenPlaces()),
                TurnstileSettings.joinPlaces(failOpen));
        changes.saveIfChanged(TurnstileSettings.FAIL_OPEN_MINUTES_KEY, String.valueOf(settings.failOpenMinutes()),
                String.valueOf(failOpenMinutes));
        changes.saveIfChanged(TurnstileSettings.ENABLED_KEY, String.valueOf(settings.enabled()),
                String.valueOf(request.enabled()));
        return view(request.enabled(), siteKey, hasSecret, places, request.passHours(), SettingLines.join(agents), failOpen,
                failOpenMinutes, siteWhenBusy);
    }

    private static Set<TurnstilePlace> places(List<String> names) {
        var places = EnumSet.noneOf(TurnstilePlace.class);
        for (var name : names) {
            var place = Arrays.stream(TurnstilePlace.values())
                    .filter(candidate -> candidate.name().equals(name == null ? "" : name.toUpperCase(Locale.ROOT)))
                    .findFirst().orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "places", UNKNOWN_PLACE));
            places.add(place);
        }
        return places;
    }

    private TurnstileView view(boolean enabled, String siteKey, boolean hasSecret, Set<TurnstilePlace> places, int hours,
                               String agents, Set<TurnstilePlace> failOpen, int failOpenMinutes, boolean siteWhenBusy) {
        return new TurnstileView(enabled, siteKey, hasSecret, Arrays.stream(TurnstilePlace.values())
                .map(place -> new TurnstileView.Place(place.name(), place.label(), places.contains(place),
                        failOpen.contains(place))).toList(),
                hours, agents, !settings.disabledOnServer() && enabled && !siteKey.isEmpty() && hasSecret,
                settings.disabledOnServer(), failOpenMinutes, siteWhenBusy);
    }
}
