package com.javaboard.controller.admin.settings;

import com.javaboard.controller.admin.GroupedLayoutApi;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.settings.SiteSettingLayoutService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Arranging the settings screen (groups, order: {@link GroupedLayoutApi}). */
@AdminMenu("settings")
@RestController
@RequestMapping("/api/admin/settings")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Site Settings", description = "사이트 설정 관리 API")
public class SiteSettingLayoutAdminController extends GroupedLayoutApi {

    public SiteSettingLayoutAdminController(SiteSettingLayoutService layout) {
        super(layout);
    }
}
