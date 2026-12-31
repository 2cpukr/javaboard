package com.javaboard.controller.admin.system;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.system.AdminAlertLists;
import com.javaboard.service.system.AdminAlertPlace;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(AdminAlertPlace.SYSTEM_MENU)
@RestController
@RequestMapping("/api/admin/system-alerts")
@Tag(name = "Admin - System alerts", description = "시스템 알림 API")
public class SystemAlertApiController {

    private final AdminAlertLists alerts;

    public SystemAlertApiController(AdminAlertLists alerts) {
        this.alerts = alerts;
    }

    @PostMapping("/{id}/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "시스템 알림 확인", description = "확인하지 않은 시스템 알림을 확인 처리합니다(없으면 404). "
            + "CSRF 토큰이 필요하고 ADMIN_ALERT_CONFIRM으로 감사 기록됩니다.")
    public void confirm(@PathVariable Long id) {
        alerts.confirm(AdminAlertPlace.SYSTEM, id);
    }
}
