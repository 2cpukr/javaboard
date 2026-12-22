package com.javaboard.service.settings;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.settings.SiteSetting;
import com.javaboard.dto.common.GroupRequest;
import com.javaboard.dto.common.PlaceRequest;
import com.javaboard.dto.settings.SiteSettingResponse;
import com.javaboard.dto.settings.SiteSettingsPageView;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.common.GroupedLayoutOperations;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/**
 * How the settings screen is arranged: groups administrators make, name, order and delete, and where each setting
 * sits (its group and place), by the rules of {@link com.javaboard.service.common.GroupedLayout}. Every change is
 * audited; a move that is not possible changes and records nothing.
 */
@Service
public class SiteSettingLayoutService implements GroupedLayoutOperations {

    private final SiteSettingRepository settings;
    private final SiteSettingPlacement placement;
    private final SiteSettingService settingService;
    private final AuditRecorder auditRecorder;

    public SiteSettingLayoutService(SiteSettingRepository settings, SiteSettingPlacement placement,
                                    SiteSettingService settingService, AuditRecorder auditRecorder) {
        this.settings = settings;
        this.placement = placement;
        this.settingService = settingService;
        this.auditRecorder = auditRecorder;
    }

    /** The groups with the settings the signed-in administrator may see; a group of only others is left out. */
    @Transactional(readOnly = true)
    public SiteSettingsPageView page() {
        // Every setting in one query, then by group (a query per group took 16 on a new site).
        var byGroup = new HashMap<Long, List<SiteSettingResponse>>();
        var withHidden = new HashSet<Long>();
        for (var setting : settings.findAllByOrderBySortOrderAscSettingKeyAsc()) {
            if (!settingService.defined(setting)) {
                continue;
            }
            if (!settingService.shown(setting)) {
                withHidden.add(setting.getGroupId());
                continue;
            }
            byGroup.computeIfAbsent(setting.getGroupId(), id -> new ArrayList<>())
                    .add(settingService.toResponse(setting));
        }
        var ordered = placement.layout().groups().stream()
                .filter(group -> byGroup.containsKey(group.getId()) || !withHidden.contains(group.getId()))
                .map(group -> new SiteSettingsPageView.Group(group.getId(), group.getName(),
                        byGroup.getOrDefault(group.getId(), List.of())))
                .toList();
        return new SiteSettingsPageView(ordered, byGroup.getOrDefault(null, List.of()));
    }

    @Override
    @Transactional
    public void place(String key, PlaceRequest request) {
        var setting = settings.findById(key).filter(settingService::shown)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "설정을 찾을 수 없습니다."));
        if (request.direction() == null ? placement.layout().place(setting, request) : step(setting, request)) {
            auditRecorder.recordAdminAction(AuditAction.SITE_SETTING_PLACE, key);
        }
    }

    /** One place on the administrator's screen: past the settings they do not see, too. */
    private boolean step(SiteSetting setting, PlaceRequest request) {
        int from = shownPlace(setting);
        boolean moved = false;
        while (shownPlace(setting) == from && placement.layout().place(setting, request)) {
            moved = true;
        }
        return moved;
    }

    private int shownPlace(SiteSetting setting) {
        return placement.layout().itemsIn(setting.getGroupId()).stream().filter(settingService::shown).toList().indexOf(setting);
    }

    @Override
    @Transactional
    public Long createGroup(GroupRequest request) {
        var group = placement.layout().createGroup(request);
        auditRecorder.recordAdminAction(AuditAction.SITE_SETTING_GROUP_CREATE, String.valueOf(group.getId()));
        return group.getId();
    }

    @Override
    @Transactional
    public void updateGroup(Long id, GroupRequest request) {
        var layout = placement.layout();
        if (layout.updateGroup(layout.group(id), request)) {
            auditRecorder.recordAdminAction(AuditAction.SITE_SETTING_GROUP_UPDATE, String.valueOf(id));
        }
    }

    /** Deletes the group; its settings go last in 미분류, in their order. */
    @Override
    @Transactional
    public void deleteGroup(Long id) {
        var layout = placement.layout();
        layout.deleteGroup(layout.group(id));
        auditRecorder.recordAdminAction(AuditAction.SITE_SETTING_GROUP_DELETE, String.valueOf(id));
    }
}
