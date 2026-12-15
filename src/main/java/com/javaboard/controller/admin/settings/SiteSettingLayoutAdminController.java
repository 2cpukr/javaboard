package com.javaboard.controller.admin.settings;

import com.javaboard.controller.admin.GroupedLayoutApi;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.settings.SiteSettingLayoutService;
import com.javaboard.service.settings.SiteSettingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Deleting added settings and arranging the settings screen (groups, order: {@link GroupedLayoutApi}). */
@AdminMenu("settings")
@RestController
@RequestMapping("/api/admin/settings")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Site Settings", description = "사이트 설정 관리 API")
public class SiteSettingLayoutAdminController extends GroupedLayoutApi {

    private final SiteSettingService settings;

    public SiteSettingLayoutAdminController(SiteSettingService settings, SiteSettingLayoutService layout) {
        super(layout);
        this.settings = settings;
    }

    @DeleteMapping("/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "관리자가 추가한 설정 삭제", description = "시스템 설정은 삭제할 수 없습니다(400).")
    public void delete(@PathVariable String key) {
        settings.delete(key);
    }
}
