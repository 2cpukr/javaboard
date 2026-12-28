package com.javaboard.controller.admin.menu;

import com.javaboard.domain.security.AdminRoles;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.admin.menu.AdminMenuPins;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The groups an administrator keeps open in their own sidebar; for every administrator, as the dashboard is. */
@AdminMenu("dashboard")
@RestController
@RequestMapping("/api/admin/menu-pins")
@PreAuthorize(AdminRoles.HAS_ADMIN_ROLE)
@Tag(name = "Admin - Menu pins", description = "왼쪽 메뉴에서 늘 펼쳐 두는 그룹 API")
public class AdminMenuPinApiController {

    /** Whether the group stays open. */
    public record PinRequest(boolean pinned) {
    }

    private final AdminMenuPins pins;

    public AdminMenuPinApiController(AdminMenuPins pins) {
        this.pins = pins;
    }

    @PutMapping(value = "/{groupId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "그룹 늘 펼치기·그만두기", description = "로그인한 관리자의 왼쪽 메뉴에만 적용됩니다.")
    public void pin(@PathVariable Long groupId, @RequestBody PinRequest request,
                    @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        pins.pin(principal.getAdminUserId(), groupId, request.pinned());
    }
}
