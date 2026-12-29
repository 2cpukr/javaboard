package com.javaboard.service.settings;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.dto.settings.SettingsFile;
import com.javaboard.dto.settings.SettingsFileApplyRequest;
import com.javaboard.dto.settings.SettingsFileComparison;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.audit.AuditRecorder;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The site settings as one file a super administrator downloads, and puts back later or on another site (사용자 결정
 * 2026-12-29): an upload is first compared with the settings now, and only the ones picked there are changed, all or
 * none. Each goes through {@link SiteSettingService} (checked, audited, alerted). Secrets and the settings whose owner
 * keeps them out ({@link SiteSettingDefinitions#inFile}) are not in the file, nor taken from one. Groups and their order
 * are not in it either.
 */
@Service
public class SiteSettingsFile {

    public static final String NOT_OURS = "사이트 설정에서 내려받은 파일이 아닙니다.";
    static final String NOT_HERE = "이 사이트에 없는 설정입니다.";
    static final String KEPT_OUT = "파일로 바꿀 수 없는 설정입니다.";
    static final String CHANGED_MEANWHILE = "그사이 값이 바뀌어 저장하지 않았습니다. 파일을 다시 올리면 지금 값이 보입니다.";

    private final SiteSettingRepository repository;
    private final SiteSettingRegistry registry;
    private final SiteSettingService settings;
    private final SiteSettingWarnings warnings;
    private final AuditRecorder auditRecorder;
    private final DisplayTime displayTime;
    private final Validator validator;

    public SiteSettingsFile(SiteSettingRepository repository, SiteSettingRegistry registry, SiteSettingService settings,
                            SiteSettingWarnings warnings, AuditRecorder auditRecorder, DisplayTime displayTime,
                            Validator validator) {
        this.repository = repository;
        this.registry = registry;
        this.settings = settings;
        this.warnings = warnings;
        this.auditRecorder = auditRecorder;
        this.displayTime = displayTime;
        this.validator = validator;
    }

    /** The settings now, by key. That they were downloaded is recorded, as they tell how the site is protected. */
    @Transactional
    public SettingsFile download() {
        auditRecorder.recordAdminAction(AuditAction.SITE_SETTING_FILE_DOWNLOAD, null);
        var values = new TreeMap<>(stored());
        values.keySet().removeIf(key -> !registry.inFile(key));
        return new SettingsFile(SettingsFile.FORMAT, Instant.now().toString(), values);
    }

    /** What the file would change, and what of it cannot be; settings the file does not name stay as they are. */
    @Transactional(readOnly = true)
    public SettingsFileComparison compare(SettingsFile file) {
        if (!SettingsFile.FORMAT.equals(file.format()) || file.settings() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, NOT_OURS);
        }
        var stored = stored();
        var changes = new ArrayList<SettingsFileComparison.Change>();
        var refused = new ArrayList<SettingsFileComparison.Refused>();
        new TreeMap<>(file.settings()).forEach((key, value) -> {
            if (value != null && value.equals(stored.get(key))) {
                return;
            }
            try {
                var definition = definition(key);
                refuseUnreadable(value);
                var checked = settings.checked(definition, value);
                var now = stored.getOrDefault(key, definition.defaultValue());
                if (!checked.equals(now)) {
                    changes.add(new SettingsFileComparison.Change(key, definition.title(), now, checked,
                            warnings.warnings(key, checked)));
                }
            } catch (BusinessException refusal) {
                refused.add(new SettingsFileComparison.Refused(key, refusal.getMessage()));
            }
        });
        return new SettingsFileComparison(savedAt(file), changes, refused);
    }

    /** Changes the picked settings together: one that is refused, or was changed since it was shown (409), stops all. */
    @Transactional
    public void apply(SettingsFileApplyRequest request) {
        var stored = stored();
        for (var item : request.settings()) {
            try {
                var definition = definition(item.key());
                if (!item.now().equals(stored.getOrDefault(item.key(), definition.defaultValue()))) {
                    throw new BusinessException(HttpStatus.CONFLICT, CHANGED_MEANWHILE);
                }
                settings.updateSetting(new SiteSettingUpdateRequest(item.key(), item.value()));
            } catch (BusinessException refusal) {
                throw new BusinessException(refusal.getStatus(), item.key() + ": " + refusal.getMessage());
            }
        }
    }

    private SiteSettingDefinition definition(String key) {
        var definition = registry.find(key).orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, NOT_HERE));
        if (!registry.inFile(key)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, KEPT_OUT);
        }
        return definition;
    }

    /** The same rules {@link #apply} is sent under, told per setting instead of refusing the whole file. */
    private void refuseUnreadable(String value) {
        validator.validateValue(SettingsFileApplyRequest.Item.class, "value", value).stream().findFirst()
                .ifPresent(broken -> {
                    throw new BusinessException(HttpStatus.BAD_REQUEST, broken.getMessage());
                });
    }

    private Map<String, String> stored() {
        return repository.findAll().stream().filter(settings::defined).filter(row -> row.getSettingValue() != null)
                .collect(Collectors.toMap(SiteSetting::getSettingKey, SiteSetting::getSettingValue));
    }

    private String savedAt(SettingsFile file) {
        try {
            return file.savedAt() == null ? null : displayTime.formatMinutes(Instant.parse(file.savedAt()));
        } catch (DateTimeParseException exception) {
            return null;
        }
    }
}
