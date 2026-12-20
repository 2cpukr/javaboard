package com.javaboard.service.report;

import com.javaboard.dto.settings.SiteSettingUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Saves the report reasons for the admin screen through {@link SiteSettingService}, so the change is audited as
 * {@code SITE_SETTING_UPDATE} and {@link ReportReasons} reads it again.
 */
@Service
public class ReportReasonAdminService {

    private final ReportReasons reasons;
    private final SiteSettingService settings;

    public ReportReasonAdminService(ReportReasons reasons, SiteSettingService settings) {
        this.reasons = reasons;
        this.settings = settings;
    }

    /** Replaces the list (400 on field {@code reasons} when it cannot be stored); returns the list saved. */
    @Transactional
    public List<String> update(String value) {
        var parsed = ReportReasons.parse(value)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "reasons", ReportReasons.INVALID));
        if (!parsed.equals(reasons.list())) {
            settings.updateSetting(new SiteSettingUpdateRequest(ReportReasons.KEY, String.join("\n", parsed)));
        }
        return parsed;
    }
}
