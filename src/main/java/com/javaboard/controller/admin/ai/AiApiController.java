package com.javaboard.controller.admin.ai;

import com.javaboard.dto.ai.AiChoiceRequest;
import com.javaboard.dto.ai.AiPricesRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.ai.AiAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(AiAdminService.MENU)
@RestController
@RequestMapping("/api/admin/ai")
@Tag(name = "Admin - AI", description = "AI 설정 API (최고 관리자)")
public class AiApiController {

    private final AiAdminService service;

    public AiApiController(AiAdminService service) {
        this.service = service;
    }

    @PutMapping(value = "/choice", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "쓸 AI 저장", description = "먼저 쓸 AI(first)와 안 될 때 대신 쓸 AI(second, none이면 쓰지 않음). "
            + "바뀐 값마다 SITE_SETTING_UPDATE로 감사 기록됩니다.")
    public void choose(@RequestBody AiChoiceRequest request) {
        service.choose(request);
    }

    @PutMapping(value = "/prices", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "AI 단가 저장", description = "AI마다 입력·출력 100만 토큰의 달러(0~1000, 소수 넷째 자리까지). "
            + "저장한 뒤의 호출부터 사용 통계의 비용을 이 값으로 어림합니다.")
    public void price(@RequestBody AiPricesRequest request) {
        service.price(request);
    }
}
