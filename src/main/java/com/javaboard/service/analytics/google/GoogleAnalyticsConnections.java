package com.javaboard.service.analytics.google;

import com.javaboard.domain.analytics.GoogleAnalyticsConnection;
import com.javaboard.domain.audit.AuditAction;
import com.javaboard.repository.analytics.GoogleAnalyticsConnectionRepository;
import com.javaboard.service.analytics.SiteAnalytics;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** The stored connection to a Google account: one at most, changed together with its audit record. */
@Service
public class GoogleAnalyticsConnections {

    private static final String TARGET = "google-analytics";

    private final GoogleAnalyticsConnectionRepository repository;
    private final SiteAnalytics analytics;
    private final SettingChanges settings;
    private final AuditRecorder audit;

    public GoogleAnalyticsConnections(GoogleAnalyticsConnectionRepository repository, SiteAnalytics analytics,
                                      SettingChanges settings, AuditRecorder audit) {
        this.repository = repository;
        this.analytics = analytics;
        this.settings = settings;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Optional<GoogleAnalyticsConnection> current() {
        return repository.findFirstByOrderByIdDesc();
    }

    /** In place of the one before; the property stays, so connecting the same account again shows its numbers at once. */
    @Transactional
    public void replace(String email, String sealedToken) {
        repository.deleteAllInBatch();
        repository.save(new GoogleAnalyticsConnection(email, sealedToken));
        audit.recordAdminAction(AuditAction.GOOGLE_ANALYTICS_CONNECT, TARGET);
    }

    /** Forgets the account and the property chosen from its list. */
    @Transactional
    public void remove() {
        repository.deleteAllInBatch();
        settings.saveIfChanged(SiteAnalytics.PROPERTY_KEY, analytics.property(), "");
        audit.recordAdminAction(AuditAction.GOOGLE_ANALYTICS_DISCONNECT, TARGET);
    }
}
