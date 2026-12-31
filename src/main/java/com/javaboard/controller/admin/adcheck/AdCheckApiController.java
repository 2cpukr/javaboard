package com.javaboard.controller.admin.adcheck;

import com.javaboard.dto.adcheck.AdCheckSettingsRequest;
import com.javaboard.dto.adcheck.AdCheckTry;
import com.javaboard.dto.adcheck.AdCheckTryRequest;
import com.javaboard.dto.ai.AiPromptRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.adcheck.AdCheckAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@AdminMenu(AdCheckAdminService.MENU)
@RestController
@RequestMapping("/api/admin/ad-check")
@Tag(name = "Admin - Ad check", description = "AI로 광고 글 찾기 API (최고 관리자)")
public class AdCheckApiController {

    private final AdCheckAdminService service;

    public AdCheckApiController(AdCheckAdminService service) {
        this.service = service;
    }

    @PutMapping(value = "/settings", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "AI 광고 글 찾기 설정 저장", description = "댓글도 볼지, 사진도 볼지, 하루 한도, 신고 관리에 올릴 점수, 비밀글로 바꿀 점수(0은 안 바꿈). 바뀌면 SITE_SETTING_UPDATE로 감사 기록됩니다. 볼 게시판은 게시판 설정에서 켭니다.")
    public void update(@RequestBody AdCheckSettingsRequest request) {
        service.update(request);
    }

    @PutMapping(value = "/prompts/{ai}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "AI별 프롬프트 저장", description = "openai, deepseek, claude 가운데 하나에게 광고로 보는 기준(1~2000자). 이미 올라간 의심 글은 그대로입니다.")
    public void updatePrompt(@PathVariable String ai, @RequestBody AiPromptRequest request) {
        service.updatePrompt(ai, request.prompt());
    }

    @PostMapping(value = "/try", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "AI 광고 글 찾기 시험", description = "붙여 넣은 제목과 본문을 키가 있는 AI 모두에게 보낸 프롬프트로 묻습니다. "
            + "글과 결과는 저장하지 않고 호출 수만 사용 통계에 셉니다. 한 번에 하나씩(429)")
    public List<AdCheckTry> tryOut(@RequestBody AdCheckTryRequest request) {
        return service.tryOut(request);
    }
}
