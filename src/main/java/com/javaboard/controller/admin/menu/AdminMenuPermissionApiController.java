package com.javaboard.controller.admin.menu;

import com.javaboard.dto.admin.AdminMenuPermissionsRequest;
import com.javaboard.dto.admin.AdminMenuPermissionsView;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.admin.AdminPermissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * An administrator's menu levels, set on 메뉴 관리: by super administrators, and by the administrators they trust with it
 * within their own levels. Who may change whom and what is checked by {@link AdminPermissionService}.
 */
@AdminMenu(AdminMenu.CHECKED_BY_SERVICE)
@RestController
@RequestMapping("/api/admin/users/{id}/menu-permissions")
@Tag(name = "Admin - Menus")
public class AdminMenuPermissionApiController {

    private final AdminPermissionService permissions;

    public AdminMenuPermissionApiController(AdminPermissionService permissions) {
        this.permissions = permissions;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "관리자 메뉴 권한 조회",
            description = "최고 관리자와 메뉴 권한 주기를 맡은 관리자만 호출할 수 있습니다. 관리자(ADMIN)의 메뉴별 권한(NONE·READ·MANAGE)을 "
                    + "돌려줍니다. 최고 관리자 계정은 항상 모든 권한이라 400이고, 맡은 관리자가 자기나 다른 맡은 관리자를 조회하면 403입니다.")
    public AdminMenuPermissionsView menuPermissions(@PathVariable Long id) {
        return permissions.view(id);
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "관리자 메뉴 권한 저장",
            description = "메뉴 키별 NONE·READ·MANAGE 전체로 바꾸며 빠진 메뉴는 NONE입니다. 맡은 관리자는 자기가 가진 권한까지만 줄 수 있고(넘으면 403), "
                    + "그보다 높은 권한은 빼고 보내며 그대로 남습니다. menuGranter(메뉴 권한 주기를 맡김)는 최고 관리자만 보낼 수 있습니다. "
                    + "ADMIN_PERMISSION_UPDATE로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    public AdminMenuPermissionsView updateMenuPermissions(@PathVariable Long id,
                                                          @Valid @RequestBody AdminMenuPermissionsRequest request) {
        return permissions.update(id, request.menus(), request.menuGranter());
    }
}
