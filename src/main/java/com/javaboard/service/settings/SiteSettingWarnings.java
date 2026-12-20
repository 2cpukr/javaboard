package com.javaboard.service.settings;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * The warnings for a value an administrator is choosing for a system setting, from every
 * {@link SiteSettingChangeWarning} bean. Settings added by administrators and values the setting would refuse have
 * none (saving says what is wrong).
 */
@Service
public class SiteSettingWarnings {

    private final SiteSettingRegistry registry;
    private final List<SiteSettingChangeWarning> warnings;

    public SiteSettingWarnings(SiteSettingRegistry registry, List<SiteSettingChangeWarning> warnings) {
        this.registry = registry;
        this.warnings = List.copyOf(warnings);
    }

    @Transactional(readOnly = true)
    public List<String> warnings(String key, String value) {
        return registry.find(key).flatMap(definition -> definition.normalize(value))
                .map(normalized -> warnings.stream().map(warning -> warning.warning(key, normalized))
                        .flatMap(Optional::stream).toList())
                .orElse(List.of());
    }
}
