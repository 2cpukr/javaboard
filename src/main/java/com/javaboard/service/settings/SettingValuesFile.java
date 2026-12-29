package com.javaboard.service.settings;

import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.dto.settings.SettingsFileChoices;
import com.javaboard.dto.settings.SettingsFileComparison.Change;
import com.javaboard.dto.settings.SettingsFileComparison.Refused;
import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.settings.SiteSettingGroupRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.common.ArrangementChanges;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The setting values of the settings file ({@link SettingsFileService}), chosen by their group on the settings screen.
 * Secrets and the settings whose owner keeps them out ({@link SiteSettingDefinitions#inFile}) are not in the file, nor
 * taken from one. Each change goes through {@link SiteSettingService} (checked, audited, alerted).
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class SettingValuesFile {

    static final String NOT_HERE = "이 사이트에 없는 설정입니다.";
    static final String KEPT_OUT = "파일로 바꿀 수 없는 설정입니다.";
    static final long UNGROUPED = 0;

    private final SiteSettingRepository repository;
    private final SiteSettingGroupRepository groups;
    private final SiteSettingRegistry registry;
    private final SiteSettingService settings;
    private final SiteSettingWarnings warnings;
    private final Validator validator;

    public SettingValuesFile(SiteSettingRepository repository, SiteSettingGroupRepository groups, SiteSettingRegistry registry,
                             SiteSettingService settings, SiteSettingWarnings warnings, Validator validator) {
        this.repository = repository;
        this.groups = groups;
        this.registry = registry;
        this.settings = settings;
        this.warnings = warnings;
        this.validator = validator;
    }

    /** The groups in the order of the settings screen (미분류 last), without those that have nothing for the file. */
    List<SettingsFileChoices.Group> groups() {
        var counts = inFile().collect(Collectors.groupingBy(SettingValuesFile::groupId, Collectors.counting()));
        var shown = new ArrayList<SettingsFileChoices.Group>();
        for (var group : groups.findAllByOrderBySortOrderAscIdAsc()) {
            if (counts.containsKey(group.getId())) {
                shown.add(new SettingsFileChoices.Group(group.getId(), group.getName(), counts.get(group.getId()).intValue()));
            }
        }
        if (counts.containsKey(UNGROUPED)) {
            shown.add(new SettingsFileChoices.Group(UNGROUPED, ArrangementChanges.UNGROUPED, counts.get(UNGROUPED).intValue()));
        }
        return shown;
    }

    /** The name of the group the site title is in, {@code null} for none. */
    String titleGroup() {
        return repository.findById(GeneralSiteSettings.TITLE_KEY).map(SiteSetting::getGroupId).flatMap(groups::findById)
                .map(group -> group.getName()).orElse(null);
    }

    /** The values now of the settings in these groups, by key. */
    Map<String, String> of(Set<Long> chosen) {
        return inFile().filter(row -> chosen.contains(groupId(row)))
                .collect(Collectors.toMap(SiteSetting::getSettingKey, SiteSetting::getSettingValue, (a, b) -> a, TreeMap::new));
    }

    private Stream<SiteSetting> inFile() {
        return repository.findAll().stream().filter(settings::defined)
                .filter(row -> row.getSettingValue() != null && registry.inFile(row.getSettingKey()));
    }

    private static long groupId(SiteSetting setting) {
        return setting.getGroupId() == null ? UNGROUPED : setting.getGroupId();
    }

    /** Adds the values that would change, and those that differ but are not taken. */
    void compare(Map<String, String> uploaded, List<Change> changes, List<Refused> refused) {
        var stored = repository.findAll().stream().filter(settings::defined).filter(row -> row.getSettingValue() != null)
                .collect(Collectors.toMap(SiteSetting::getSettingKey, SiteSetting::getSettingValue));
        new TreeMap<>(uploaded).forEach((key, value) -> {
            if (value != null && value.equals(stored.get(key))) {
                return;
            }
            try {
                var definition = definition(key);
                refuseUnreadable(value);
                var checked = settings.checked(definition, value);
                var now = stored.getOrDefault(key, definition.defaultValue());
                if (!checked.equals(now)) {
                    changes.add(new Change(key, definition.title(), now, checked, warnings.warnings(key, checked)));
                }
            } catch (BusinessException refusal) {
                refused.add(new Refused(null, key, refusal.getMessage()));
            }
        });
    }

    void apply(List<Change> changes) {
        for (var change : changes) {
            try {
                settings.updateSetting(new SiteSettingUpdateRequest(change.key(), change.value()));
            } catch (BusinessException refusal) {
                throw new BusinessException(refusal.getStatus(), change.key() + ": " + refusal.getMessage());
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

    /** The rules a value typed on the settings screen passes before the setting's own. */
    private void refuseUnreadable(String value) {
        validator.validateValue(SiteSettingUpdateRequest.class, "settingValue", value).stream().findFirst()
                .ifPresent(broken -> {
                    throw new BusinessException(HttpStatus.BAD_REQUEST, broken.getMessage());
                });
    }
}
