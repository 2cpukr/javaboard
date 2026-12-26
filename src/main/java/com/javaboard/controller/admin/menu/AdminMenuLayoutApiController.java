package com.javaboard.controller.admin.menu;

import com.javaboard.controller.admin.GroupedLayoutApi;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.admin.menu.AdminMenuLayoutService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Arranging the admin sidebar (groups, order: {@link GroupedLayoutApi}); super administrators only. */
@AdminMenu("menus")
@RestController
@RequestMapping("/api/admin/menus")
@PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
@Tag(name = "Admin - Menus", description = "관리자 메뉴 그룹·순서 API (최고 관리자)")
public class AdminMenuLayoutApiController extends GroupedLayoutApi {

    public AdminMenuLayoutApiController(AdminMenuLayoutService layout) {
        super(layout);
    }
}
