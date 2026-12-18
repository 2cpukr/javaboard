package com.javaboard.service.settings;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.dto.settings.SiteSettingResponse;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.settings.SiteSettingGroupRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Reads, saves and deletes site settings. Settings listed in {@link SiteSettingRegistry} (system settings) are checked
 * and stored in their standard form with their defined value type and description, and are never deleted; other keys
 * (added by administrators) are stored as given and may be deleted. A new setting goes last in its group
 * ({@link SiteSettingPlacement}). Each change publishes a {@link SiteSettingChangedEvent}, so the beans that cache a
 * setting drop it after commit. Groups and order: {@link SiteSettingLayoutService}.
 */
@Service
public class SiteSettingService {

    public static final String SYSTEM_NOT_DELETABLE = "시스템 설정은 삭제할 수 없습니다.";

    private final SiteSettingRepository repository;
    private final SiteSettingGroupRepository groups;
    private final AuditRecorder auditRecorder;
    private final SiteSettingRegistry registry;
    private final SiteSettingPlacement placement;
    private final ApplicationEventPublisher events;
    private final List<SiteSettingChangeCheck> checks;

    public SiteSettingService(SiteSettingRepository repository, SiteSettingGroupRepository groups,
                              AuditRecorder auditRecorder, SiteSettingRegistry registry, SiteSettingPlacement placement,
                              ApplicationEventPublisher events, List<SiteSettingChangeCheck> checks) {
        this.repository = repository;
        this.groups = groups;
        this.auditRecorder = auditRecorder;
        this.registry = registry;
        this.placement = placement;
        this.events = events;
        this.checks = checks;
    }

    @Transactional(readOnly = true)
    public List<SiteSettingResponse> findAll() {
        return repository.findAll(Sort.by("settingKey")).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public long count() {
        return repository.count();
    }

    @Transactional
    public SiteSettingResponse updateSetting(SiteSettingUpdateRequest request) {
        var definition = registry.find(request.settingKey());
        var existing = repository.findById(request.settingKey());
        if (definition.filter(SiteSettingDefinition::isSecret).isPresent() && keepsSecret(request.settingValue())
                && existing.isPresent()) {
            // The screen only ever had the mask: keep the stored secret.
            return toResponse(existing.get());
        }
        String value = definition.map(known -> known.normalize(request.settingValue()).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, known.invalidMessage())))
                .orElse(request.settingValue());
        if (definition.isPresent()) {
            checks.forEach(check -> check.check(request.settingKey(), value));
        }
        // A known setting keeps its own type, whatever the client sent.
        String valueType = definition.map(SiteSettingDefinition::valueType).orElse(request.valueType());
        SiteSetting setting = existing.orElseGet(() ->
                new SiteSetting(request.settingKey(), value, valueType, request.description()));
        setting.setSettingValue(value);
        setting.setValueType(valueType);
        if (request.description() != null && definition.isEmpty()) {
            setting.setDescription(request.description());
        }
        if (existing.isEmpty()) {
            placement.placeAtEnd(setting, group(request.groupId()));
        }
        SiteSetting saved = repository.saveAndFlush(setting);
        auditRecorder.recordAdminAction(AuditAction.SITE_SETTING_UPDATE, saved.getSettingKey());
        events.publishEvent(new SiteSettingChangedEvent(saved.getSettingKey()));
        return toResponse(saved);
    }

    /** Deletes a setting an administrator added; system settings are refused (400). */
    @Transactional
    public void delete(String key) {
        if (registry.isSystem(key)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, SYSTEM_NOT_DELETABLE);
        }
        var setting = repository.findById(key)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "설정을 찾을 수 없습니다."));
        repository.delete(setting);
        auditRecorder.recordAdminAction(AuditAction.SITE_SETTING_DELETE, key);
        events.publishEvent(new SiteSettingChangedEvent(key));
    }

    /** A saved secret when the screen sends back the mask or nothing (keep it). */
    private static boolean keepsSecret(String value) {
        return value == null || value.isBlank() || value.equals(SiteSettingDefinition.SECRET_MASK);
    }

    /** A {@link SiteSettingDefinition#SECRET} value goes out as the mask (or empty when none is saved), never as itself. */
    public SiteSettingResponse toResponse(SiteSetting setting) {
        var value = SiteSettingDefinition.SECRET.equals(setting.getValueType())
                ? (setting.getSettingValue() == null || setting.getSettingValue().isEmpty() ? "" : SiteSettingDefinition.SECRET_MASK)
                : setting.getSettingValue();
        return new SiteSettingResponse(setting.getSettingKey(), value,
                setting.getValueType(), setting.getDescription(), setting.getUpdatedAt(), setting.getGroupId(),
                setting.getSortOrder(), registry.isSystem(setting.getSettingKey()),
                registry.page(setting.getSettingKey()).orElse(null), registry.choices(setting.getSettingKey()));
    }

    private Long group(Long groupId) {
        if (groupId != null && !groups.existsById(groupId)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "groupId", "설정 그룹을 찾을 수 없습니다.");
        }
        return groupId;
    }
}
