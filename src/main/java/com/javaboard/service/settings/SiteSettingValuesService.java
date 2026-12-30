package com.javaboard.service.settings;

import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.exception.InvalidFieldsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;

/** Saves what was changed on the settings screen at once: all of it, or nothing with the reason for each value refused. */
@Service
public class SiteSettingValuesService {

    private final SiteSettingService settings;
    private final SettingScreenAccess screens;

    public SiteSettingValuesService(SiteSettingService settings, SettingScreenAccess screens) {
        this.settings = settings;
        this.screens = screens;
    }

    @Transactional
    public void save(List<SiteSettingUpdateRequest> changes) {
        changes.forEach(change -> screens.requireChange(change.settingKey()));
        var refused = new LinkedHashMap<String, List<String>>();
        for (int at = 0; at < changes.size(); at++) {
            try {
                settings.updateSetting(changes.get(at));
            } catch (BusinessException refusal) {
                refused.put("settings[" + at + "].settingValue", List.of(refusal.getMessage()));
            }
        }
        if (!refused.isEmpty()) {
            throw new InvalidFieldsException(refused);
        }
    }
}
