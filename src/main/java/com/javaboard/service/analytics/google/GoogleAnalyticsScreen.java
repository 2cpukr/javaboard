package com.javaboard.service.analytics.google;

import com.javaboard.dto.analytics.GoogleAnalyticsProperty;
import com.javaboard.dto.analytics.GoogleAnalyticsSetup;
import com.javaboard.dto.analytics.GoogleAnalyticsView;
import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.service.common.KeptValue;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The admin screen of Google Analytics: how far it is connected, and the numbers of a period, kept in memory for
 * {@code javaboard.analytics.google.keep} (an hour) so that opening the screen seldom asks Google. Nothing is stored.
 * Google is asked outside any transaction, so a slow answer holds no database connection.
 */
@Service
public class GoogleAnalyticsScreen {

    /** The periods to choose from, in days. */
    public static final List<Integer> PERIODS = List.of(7, 28, 90);
    private static final int DEFAULT_PERIOD = 28;

    /** One property's numbers by period, and why the last question for a period failed (no entry: it did not). */
    private record Kept(String property, Map<Integer, KeptValue<GoogleAnalyticsView>> periods, Map<Integer, String> problems) {
    }

    /** The numbers, and why newer ones could not be read ({@code null}: they could). */
    public record Numbers(GoogleAnalyticsView view, String problem) {
    }

    private final SiteAnalytics analytics;
    private final GoogleAnalyticsAccount account;
    private final GoogleAnalyticsApi api;
    private final GoogleAnalyticsReader reader;
    private final SettingChanges changes;
    private final Duration keep;
    private volatile Kept kept = new Kept("", Map.of(), Map.of());

    public GoogleAnalyticsScreen(SiteAnalytics analytics, GoogleAnalyticsAccount account, GoogleAnalyticsApi api, GoogleAnalyticsReader reader,
                                 SettingChanges changes, @Value("${javaboard.analytics.google.keep:1h}") Duration keep) {
        this.analytics = analytics;
        this.account = account;
        this.api = api;
        this.reader = reader;
        this.changes = changes;
        this.keep = keep;
    }

    public GoogleAnalyticsSetup setup() {
        var email = account.email();
        return new GoogleAnalyticsSetup(!analytics.id().isEmpty(), account.registered(), email.isPresent(), email.orElse(""),
                analytics.property());
    }

    /** What the connected account may view, asked for when one is to be chosen. */
    public List<GoogleAnalyticsProperty> properties() {
        return api.properties();
    }

    public static int period(Integer days) {
        return days != null && PERIODS.contains(days) ? days : DEFAULT_PERIOD;
    }

    /**
     * The numbers of a period of {@link #PERIODS}.
     *
     * @throws GoogleAnalyticsRefusal when there are none yet and Google gives none
     */
    public Numbers numbers(String property, int days) {
        var of = keptOf(property);
        var view = of.periods().computeIfAbsent(days, key -> new KeptValue<>(keep)).get(() -> {
            try {
                var read = reader.read(property, days);
                of.problems().remove(days);
                return read;
            } catch (GoogleAnalyticsRefusal refusal) {
                of.problems().put(days, refusal.getMessage());
                throw refusal;
            }
        });
        return new Numbers(view, of.problems().get(days));
    }

    /** Saves the property once Google has shown it to the connected account; refused otherwise. */
    public void choose(String typed) {
        var property = SiteAnalytics.requirePropertyId(typed);
        reader.check(property);
        changes.saveIfChanged(SiteAnalytics.PROPERTY_KEY, analytics.property(), property);
    }

    /** Ends the connection and forgets its numbers; false when Google could not be told. */
    public boolean disconnect() {
        boolean told = account.disconnect();
        synchronized (this) {
            kept = new Kept("", Map.of(), Map.of());
        }
        return told;
    }

    private synchronized Kept keptOf(String property) {
        if (!kept.property().equals(property)) {
            kept = new Kept(property, new ConcurrentHashMap<>(), new ConcurrentHashMap<>());
        }
        return kept;
    }
}
