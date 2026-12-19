package com.javaboard.controller.admin.emergency;

import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.emergency.EmergencyAlertAdminService;
import com.javaboard.service.emergency.EmergencyAlertRulesRequest;
import com.javaboard.service.emergency.TelegramRecipientRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(EmergencyAlertAdminService.MENU)
@RestController
@RequestMapping("/api/admin/emergency-alerts")
@Tag(name = "Admin - Emergency Alerts", description = "긴급 알림(텔레그램) API")
public class EmergencyAlertApiController {

    private final EmergencyAlertAdminService service;

    public EmergencyAlertApiController(EmergencyAlertAdminService service) {
        this.service = service;
    }

    @PostMapping(value = "/recipients", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "받는 사람 등록", description = "텔레그램 chat id와 받을 알림 종류. 같은 chat id는 한 번만(409). "
            + "TELEGRAM_RECIPIENT_CREATE로 감사 기록됩니다(chat id는 남기지 않음).")
    public EmergencyAlertAdminService.RecipientView create(@Valid @RequestBody TelegramRecipientRequest body) {
        return service.create(body);
    }

    @PutMapping(value = "/recipients/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "받는 사람 수정", description = "TELEGRAM_RECIPIENT_UPDATE로 감사 기록됩니다.")
    public EmergencyAlertAdminService.RecipientView update(@PathVariable Long id, @Valid @RequestBody TelegramRecipientRequest body) {
        return service.update(id, body);
    }

    @DeleteMapping("/recipients/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "받는 사람 삭제", description = "TELEGRAM_RECIPIENT_DELETE로 감사 기록됩니다.")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    @PostMapping(value = "/recipients/{id}/test", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "시험 발송", description = "그 사람에게 시험 메시지를 보내고 텔레그램의 답을 기다립니다(5초에 한 번). "
            + "TELEGRAM_TEST로 감사 기록됩니다.")
    public EmergencyAlertAdminService.TestResult test(@PathVariable Long id) {
        return service.test(id);
    }

    @PutMapping(value = "/rules", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "스로틀링 급증 조건 저장", description = "'기간 횟수' 줄과 다시 보내는 간격(분). SITE_SETTING_UPDATE로 감사 기록됩니다.")
    public void rules(@Valid @RequestBody EmergencyAlertRulesRequest body) {
        service.updateRules(body);
    }
}
