package com.javaboard.controller.admin.menu;

import com.javaboard.controller.admin.GroupedLayoutApi;
import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.admin.menu.AdminMenuLayoutService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;


/**
 * Arranging the admin sidebar (groups, order: {@link GroupedLayoutApi}; hiding menus; starting
 * over); super administrators only.
 */
@AdminMenu("menus")
@RestController
@RequestMapping("/api/admin/menus")
@PreAuthorize(AdminRoles.HAS_SUPER_ADMIN_ROLE)
@Tag(name = "Admin - Menus", description = "관리자 메뉴 그룹·순서 API (최고 관리자)")
public class AdminMenuLayoutApiController extends GroupedLayoutApi {

    /** Whether the sidebar leaves the menu out. */
    public record HideRequest(boolean hidden) {
    }

    private final AdminMenuLayoutService layout;

    public AdminMenuLayoutApiController(AdminMenuLayoutService layout) {
        super(layout);
        this.layout = layout;
    }

    @PutMapping(value = "/{key}/hidden", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "메뉴 숨기기·다시 보이기", description = "사이드바에서만 뺍니다. 권한과 화면 주소는 그대로입니다.")
    public void hide(@PathVariable String key, @RequestBody HideRequest request) {
        layout.hide(key, request.hidden());
    }

    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "처음 배치로", description = "그룹과 메뉴를 새로 설치한 사이트의 배치로 되돌립니다.")
    public void reset() {
        layout.reset();
    }
}
