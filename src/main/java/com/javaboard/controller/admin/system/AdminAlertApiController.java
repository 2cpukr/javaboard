package com.javaboard.controller.admin.system;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.system.AdminAlerts;
import com.javaboard.service.system.SystemStatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(SystemStatusService.MENU)
@RestController
@RequestMapping("/api/admin/system-status/alerts")
@Tag(name = "Admin - Alerts", description = "관리자 알림 API")
public class AdminAlertApiController {

    private final AdminAlerts alerts;

    public AdminAlertApiController(AdminAlerts alerts) {
        this.alerts = alerts;
    }

    @PostMapping("/{id}/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "관리자 알림 확인", description = "확인하지 않은 관리자 알림을 확인 처리합니다(없으면 404). "
            + "CSRF 토큰이 필요하고 ADMIN_ALERT_CONFIRM으로 감사 기록됩니다.")
    public void confirm(@PathVariable Long id) {
        alerts.confirm(id);
    }
}
