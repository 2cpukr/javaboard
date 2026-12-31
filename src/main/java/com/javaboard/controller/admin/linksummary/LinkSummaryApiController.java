package com.javaboard.controller.admin.linksummary;

import com.javaboard.dto.linksummary.LinkSummaryPromptRequest;
import com.javaboard.dto.linksummary.LinkSummarySettingsRequest;
import com.javaboard.dto.linksummary.LinkSummaryTry;
import com.javaboard.dto.linksummary.LinkSummaryTryRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.linksummary.LinkSummaryAdminService;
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

@AdminMenu(LinkSummaryAdminService.MENU)
@RestController
@RequestMapping("/api/admin/link-summary")
@Tag(name = "Admin - Link summary", description = "링크 AI 요약 API (최고 관리자)")
public class LinkSummaryApiController {

    private final LinkSummaryAdminService service;

    public LinkSummaryApiController(LinkSummaryAdminService service) {
        this.service = service;
    }

    @PutMapping(value = "/settings", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "AI 링크 요약 설정 저장", description = "켜기, 해외 링크의 자세히 보기, 하루 한도, 요약하지 않을 사이트, 다시 읽는 때. 바뀐 값마다 SITE_SETTING_UPDATE로 감사 기록됩니다.")
    public void update(@RequestBody LinkSummarySettingsRequest request) {
        service.update(request);
    }

    @PutMapping(value = "/prompts/{ai}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "AI별 프롬프트 저장", description = "openai, deepseek, claude 가운데 하나에게 요약(prompt)과 한국어로 자세히 보기(detail) 쓰는 법(저마다 1~2000자). 이미 만든 요약은 그대로입니다.")
    public void updatePrompt(@PathVariable String ai, @RequestBody LinkSummaryPromptRequest request) {
        service.updatePrompt(ai, request);
    }

    @PostMapping(value = "/try", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "AI 링크 요약 시험", description = "페이지를 한 번 읽고 키가 있는 AI 모두에게 보낸 프롬프트로 묻습니다. 한국어가 아닌 페이지면 자세히 보기도 묻습니다. "
            + "요약은 저장하지 않고 호출 수만 사용 통계에 셉니다. 한 번에 하나씩(429), 읽을 수 없는 페이지면 400")
    public List<LinkSummaryTry> tryOut(@RequestBody LinkSummaryTryRequest request) {
        return service.tryOut(request);
    }
}
