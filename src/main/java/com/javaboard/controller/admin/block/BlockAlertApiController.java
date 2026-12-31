package com.javaboard.controller.admin.block;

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

@AdminMenu(AdminAlertPlace.BLOCK_MENU)
@RestController
@RequestMapping("/api/admin/block-alerts")
@Tag(name = "Admin - Block alerts", description = "차단 알림 API")
public class BlockAlertApiController {

    private final AdminAlertLists alerts;

    public BlockAlertApiController(AdminAlertLists alerts) {
        this.alerts = alerts;
    }

    @PostMapping("/{id}/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "차단 알림 확인", description = "확인하지 않은 차단 알림을 확인 처리합니다(없으면 404). "
            + "CSRF 토큰이 필요하고 BLOCK_ALERT_CONFIRM으로 감사 기록됩니다.")
    public void confirm(@PathVariable Long id) {
        alerts.confirm(AdminAlertPlace.BLOCKS, id);
    }
}
