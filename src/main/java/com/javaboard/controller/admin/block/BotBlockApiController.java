package com.javaboard.controller.admin.block;

import com.javaboard.dto.block.BotBlockRequest;
import com.javaboard.dto.block.BotBlockView;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.block.BotBlockAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@AdminMenu(BotBlockAdminService.MENU)
@RestController
@RequestMapping("/api/admin/bot-block")
@Tag(name = "Admin - Bot block", description = "User-Agent 차단·robots.txt API")
public class BotBlockApiController {

    private final BotBlockAdminService service;

    public BotBlockApiController(BotBlockAdminService service) {
        this.service = service;
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "봇 차단 설정 저장", description = "User-Agent에 규칙이 포함되면(대소문자 무시) 공개 화면 요청을 403·빈 본문으로 거절합니다"
            + "(관리자 화면과 /robots.txt 제외). 바뀐 값만 저장하고 SITE_SETTING_UPDATE로 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    public BotBlockView update(@Valid @RequestBody BotBlockRequest request) {
        return service.update(request);
    }
}
