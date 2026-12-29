package com.javaboard.service.settings;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.dto.settings.SettingsFileComparison.Line;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.common.Arrangement;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/** The groups of the settings screen and the places of the settings in them, in the settings file. */
@Component
@Order(10)
class SettingGroupsFilePart implements SettingsFilePart<Arrangement> {

    private final SiteSettingRepository settings;
    private final SiteSettingPlacement placement;
    private final SiteSettingRegistry registry;
    private final AuditRecorder auditRecorder;

    SettingGroupsFilePart(SiteSettingRepository settings, SiteSettingPlacement placement, SiteSettingRegistry registry,
                          AuditRecorder auditRecorder) {
        this.settings = settings;
        this.placement = placement;
        this.registry = registry;
        this.auditRecorder = auditRecorder;
    }

    @Override
    public String key() {
        return "settingGroups";
    }

    @Override
    public String title() {
        return "사이트 설정의 그룹 이름과 순서";
    }

    @Override
    public String note() {
        return null;
    }

    @Override
    public Class<Arrangement> contentType() {
        return Arrangement.class;
    }

    @Override
    public Arrangement content() {
        return placement.layout().arrangement(items());
    }

    @Override
    public Proposal propose(Arrangement uploaded, Upload upload) {
        var items = items();
        var wanted = placement.layout().rearrangement(uploaded, items, key -> key);
        var lines = wanted.changes().stream().map(change -> new Line(change.name(), change.now(), change.value())).toList();
        return new Proposal(title() + " " + lines.size() + "곳", null, null, lines, List.of(), () -> {
            placement.layout().arrange(wanted.target(), items);
            auditRecorder.recordAdminAction(AuditAction.SITE_SETTING_ARRANGE, null);
        });
    }

    private List<SiteSetting> items() {
        return settings.findAllByOrderBySortOrderAscSettingKeyAsc().stream()
                .filter(setting -> registry.isSystem(setting.getSettingKey())).toList();
    }
}
