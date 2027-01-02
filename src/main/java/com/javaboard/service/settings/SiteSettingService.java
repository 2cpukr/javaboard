package com.javaboard.service.settings;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.dto.settings.SiteSettingResponse;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;
import org.springframework.transaction.annotation.Propagation;

import java.util.List;

/**
 * Reads and saves site settings. Only the settings listed in {@link SiteSettingRegistry} (declared by the core's and
 * a site's {@link SiteSettingDefinitions}) exist for administrators: each is checked and stored in its standard form
 * with its defined value type and description; a stored row of any other key is not shown and cannot be saved. A
 * setting saved before its row was seeded goes where a newly seeded one would ({@link SiteSettingPlacement}). Each
 * change publishes a {@link SiteSettingChangedEvent}, so the beans that cache a setting drop it after commit, and one of
 * a setting only super administrators change a {@link SuperAdminSettingChangedEvent}, which is alerted. Groups and order: {@link SiteSettingLayoutService}.
 */
@Service
public class SiteSettingService {

    public static final String UNKNOWN_SETTING = "없는 설정입니다.";

    private final SiteSettingRepository repository;
    private final AuditRecorder auditRecorder;
    private final SiteSettingRegistry registry;
    private final SiteSettingPlacement placement;
    private final ApplicationEventPublisher events;
    private final List<SiteSettingChangeCheck> checks;
    private final SettingScreenAccess screens;

    public SiteSettingService(SiteSettingRepository repository, AuditRecorder auditRecorder,
                              SiteSettingRegistry registry, SiteSettingPlacement placement,
                              ApplicationEventPublisher events, List<SiteSettingChangeCheck> checks,
                              SettingScreenAccess screens) {
        this.repository = repository;
        this.auditRecorder = auditRecorder;
        this.registry = registry;
        this.placement = placement;
        this.events = events;
        this.checks = checks;
        this.screens = screens;
    }

    /** The settings the signed-in administrator may see ({@link #shown}), by key. */
    @Transactional(readOnly = true)
    public List<SiteSettingResponse> findAll() {
        return repository.findAll(Sort.by("settingKey")).stream()
                .filter(this::shown)
                .map(this::toResponse)
                .toList();
    }

    /** Whether the stored row is a setting the code declares (only those are shown and saved). */
    public boolean defined(SiteSetting setting) {
        return registry.isSystem(setting.getSettingKey());
    }

    /** Whether the row is a declared setting that the signed-in administrator may see ({@link SettingScreenAccess}). */
    public boolean shown(SiteSetting setting) {
        return defined(setting) && screens.canSee(setting.getSettingKey());
    }

    @Transactional
    public SiteSettingResponse updateSetting(SiteSettingUpdateRequest request) {
        var definition = registry.find(request.settingKey()).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, "settingKey", UNKNOWN_SETTING));
        var existing = repository.findById(request.settingKey());
        if (definition.isSecret() && keepsSecret(request.settingValue()) && existing.isPresent()) {
            // The screen only ever had the mask: keep the stored secret.
            return toResponse(existing.get());
        }
        SiteSetting saved = store(definition, existing, request.settingValue());
        auditRecorder.recordAdminAction(AuditAction.SITE_SETTING_UPDATE, saved.getSettingKey());
        return toResponse(saved);
    }

    /** The same for a screen of its own, whose box {@code field} holds the value: a refusal names that box. */
    @Transactional
    public SiteSettingResponse updateSetting(String field, SiteSettingUpdateRequest request) {
        try {
            return updateSetting(request);
        } catch (BusinessException refused) {
            throw refused.getField() != null ? refused : new BusinessException(refused.getStatus(), field, refused.getMessage());
        }
    }

    /**
     * Saves a declared setting's value as {@link #updateSetting} does but without its {@code SITE_SETTING_UPDATE} row:
     * for a feature that records its own action, or a scheduled job (a policy version taking effect).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void storeValue(String key, String value) {
        var definition = registry.find(key).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, "settingKey", UNKNOWN_SETTING));
        store(definition, repository.findById(key), value);
    }

    /** The value in its standard form, as it would be saved; refuses (400) one that cannot be. */
    public String checked(SiteSettingDefinition definition, String requested) {
        String value = definition.normalize(requested).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, definition.invalidMessage()));
        checks.forEach(check -> check.check(definition.key(), value));
        return value;
    }

    private SiteSetting store(SiteSettingDefinition definition, Optional<SiteSetting> existing, String requested) {
        String value = checked(definition, requested);
        SiteSetting setting = existing.orElseGet(() ->
                new SiteSetting(definition.key(), definition.defaultValue(), definition.valueType(), definition.description()));
        var before = setting.getSettingValue();
        setting.setSettingValue(value);
        setting.setValueType(definition.valueType());
        if (existing.isEmpty()) {
            placement.placeNewSystemSetting(setting);
        }
        SiteSetting saved = repository.saveAndFlush(setting);
        events.publishEvent(new SiteSettingChangedEvent(saved.getSettingKey()));
        if (registry.superAdminOnly(definition.key()) && !value.equals(before)) {
            events.publishEvent(SuperAdminSettingChangedEvent.of(definition, before, value));
        }
        return saved;
    }

    /** A saved secret when the screen sends back the mask or nothing (keep it). */
    private static boolean keepsSecret(String value) {
        return value == null || value.isBlank() || value.equals(SiteSettingDefinition.SECRET_MASK);
    }

    /**
     * The description is the code's, not the one stored when the row was seeded: administrators cannot change it, so
     * an old one would stay for good. The value type is the code's too. A {@link SiteSettingDefinition#SECRET} value goes out as the mask (or
     * empty when none is saved), never as itself.
     */
    public SiteSettingResponse toResponse(SiteSetting setting) {
        var value = SiteSettingDefinition.SECRET.equals(setting.getValueType())
                ? (setting.getSettingValue() == null || setting.getSettingValue().isEmpty() ? "" : SiteSettingDefinition.SECRET_MASK)
                : setting.getSettingValue();
        var definition = registry.find(setting.getSettingKey());
        var description = definition.map(SiteSettingDefinition::description).orElseGet(setting::getDescription);
        var valueType = definition.map(SiteSettingDefinition::valueType).orElseGet(setting::getValueType);
        return new SiteSettingResponse(setting.getSettingKey(), value,
                valueType, description, setting.getUpdatedAt(), setting.getGroupId(),
                setting.getSortOrder(), registry.page(setting.getSettingKey()).orElse(null), registry.choices(setting.getSettingKey()));
    }
}
