package com.javaboard.service.policy;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.dto.policy.PolicyDocumentView;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;
import java.util.function.Function;
import java.util.Map;
import java.util.Collection;
import java.util.ArrayList;
import java.util.Optional;

/**
 * Reads and saves the policy documents ({@link PolicyDocuments}) and switches the optional agreements on or off.
 * Saving goes through {@link SiteSettingService}, so it is audited as {@code SITE_SETTING_UPDATE} with the setting key,
 * like any setting change.
 */
@Service
public class PolicyDocumentService {

    public static final String NOT_FOUND = "약관·방침 문서를 찾을 수 없습니다.";

    private final PolicyDocuments documents;
    private final SiteSettingRepository settings;
    private final SiteSettingService siteSettingService;
    private final DisplayTime displayTime;

    public PolicyDocumentService(PolicyDocuments documents, SiteSettingRepository settings,
                                 SiteSettingService siteSettingService, DisplayTime displayTime) {
        this.documents = documents;
        this.settings = settings;
        this.siteSettingService = siteSettingService;
        this.displayTime = displayTime;
    }

    @Transactional(readOnly = true)
    public List<PolicyDocumentView> all() {
        var stored = stored(documents.all());
        return documents.all().stream().map(document -> view(document, stored)).toList();
    }

    /** The document with this id, or empty for an unknown id. */
    @Transactional(readOnly = true)
    public Optional<PolicyDocumentView> find(String id) {
        return documents.find(id).map(this::view);
    }

    /** The agreements a sign-up asks for: the required ones, then the optional ones switched on. */
    @Transactional(readOnly = true)
    public List<PolicyDocumentView> signupConsents() {
        var asked = documents.all().stream().filter(document -> document.consent() == PolicyConsent.REQUIRED
                || document.optional()).toList();
        var stored = stored(asked);
        return asked.stream().map(document -> view(document, stored)).filter(PolicyDocumentView::enabled).toList();
    }

    /** The optional agreements switched on now (offered at sign-up and on the member page). */
    @Transactional(readOnly = true)
    public List<PolicyDocumentView> enabledOptional() {
        var stored = stored(documents.optional());
        return documents.optional().stream().map(document -> view(document, stored))
                .filter(PolicyDocumentView::enabled).toList();
    }

    /** Switches an optional agreement on or off (400 for a document that is not optional). */
    @Transactional
    public PolicyDocumentView setEnabled(String id, boolean enabled) {
        var document = documents.find(id).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, NOT_FOUND));
        if (!document.optional()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "enabled", "선택 동의 항목만 사용 여부를 바꿀 수 있습니다.");
        }
        if (enabled != enabled(document)) {
            siteSettingService.updateSetting(new SiteSettingUpdateRequest(document.enabledKey(), String.valueOf(enabled),
                    "BOOLEAN", null));
        }
        return view(document);
    }

    /** Replaces the document's text (line breaks kept as {@code \n}). */
    @Transactional
    public PolicyDocumentView update(String id, String content) {
        var document = documents.find(id).orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, NOT_FOUND));
        var text = content.replace("\r\n", "\n").replace('\r', '\n');
        siteSettingService.updateSetting(new SiteSettingUpdateRequest(document.settingKey(), text, "STRING", null));
        return view(document);
    }

    private PolicyDocumentView view(PolicyDocument document) {
        return view(document, stored(List.of(document)));
    }

    /** The documents' texts and switches in one query, by setting key. */
    private Map<String, SiteSetting> stored(Collection<PolicyDocument> wanted) {
        var keys = new ArrayList<String>();
        for (var document : wanted) {
            keys.add(document.settingKey());
            if (document.optional()) {
                keys.add(document.enabledKey());
            }
        }
        return settings.findAllById(keys).stream()
                .collect(Collectors.toMap(SiteSetting::getSettingKey, Function.identity()));
    }

    private PolicyDocumentView view(PolicyDocument document, Map<String, SiteSetting> stored) {
        var text = Optional.ofNullable(stored.get(document.settingKey()));
        var content = text.map(SiteSetting::getSettingValue).orElse("");
        var updatedAt = content.isBlank() ? null : text.map(SiteSetting::getUpdatedAt).map(displayTime::formatDate).orElse(null);
        return new PolicyDocumentView(document.id(), document.title(), content, updatedAt, document.consent().name(),
                document.consent().label(), enabled(document, stored));
    }

    private boolean enabled(PolicyDocument document) {
        return enabled(document, stored(List.of(document)));
    }

    private static boolean enabled(PolicyDocument document, Map<String, SiteSetting> stored) {
        return !document.optional() || Optional.ofNullable(stored.get(document.enabledKey()))
                .map(SiteSetting::getSettingValue).map(value -> value.strip().equalsIgnoreCase("true")).orElse(false);
    }
}
