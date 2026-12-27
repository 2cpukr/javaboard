package com.javaboard.controller.admin.block;

import com.javaboard.dto.block.TurnstileRequest;
import com.javaboard.dto.block.TurnstileView;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.block.BotBlockAdminService;
import com.javaboard.service.block.TurnstileAdminService;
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
@RequestMapping("/api/admin/bot-block/turnstile")
@Tag(name = "Admin - Bot block", description = "User-Agent 차단·robots.txt API")
public class TurnstileApiController {

    private final TurnstileAdminService service;

    public TurnstileApiController(TurnstileAdminService service) {
        this.service = service;
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Cloudflare Turnstile 설정 저장", description = "켜면 고른 곳에서 통과 기록이 없는 IP+브라우저를 "
            + "Cloudflare 확인 화면으로 보냅니다. 비밀 키를 비우면 저장된 키를 그대로 둡니다. 바뀐 값만 저장하고 "
            + "SITE_SETTING_UPDATE로(키 이름만) 감사 기록됩니다. CSRF 토큰이 필요합니다.")
    public TurnstileView update(@Valid @RequestBody TurnstileRequest request) {
        return service.update(request);
    }
}
