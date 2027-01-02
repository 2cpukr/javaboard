package com.javaboard.controller.admin.marketing;

import com.javaboard.domain.marketing.MarketingAudience;
import com.javaboard.domain.marketing.MarketingKind;
import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.dto.marketing.MarketingRequest;
import com.javaboard.security.menu.AdminMenu;
import com.javaboard.service.marketing.MailingReach;
import com.javaboard.service.marketing.MarketingAdminService;
import com.javaboard.service.marketing.MarketingConsentNotice;
import com.javaboard.service.marketing.MarketingSettings;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@AdminMenu(MarketingAdminService.MENU)
@RestController
@RequestMapping("/api/admin/marketing")
@Tag(name = "Admin - Marketing", description = "마케팅·공지 발송 API")
public class MarketingAdminApiController {

    private final MarketingAdminService marketing;
    private final MarketingSettings settings;
    private final MailingReach reach;

    public MarketingAdminApiController(MarketingAdminService marketing, MarketingSettings settings,
                                       MailingReach reach) {
        this.reach = reach;
        this.marketing = marketing;
        this.settings = settings;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "발송 예약", description = "정한 시각(없으면 바로)에 큐에서 보냅니다. CSRF 토큰이 필요하고 "
            + "MARKETING_CREATE로 감사 기록됩니다.")
    public Map<String, Long> create(@Valid @RequestBody MarketingRequest request) {
        return Map.of("id", marketing.create(request));
    }

    /** How many members a mailing would go to now. */
    public record Reach(long members) {
    }

    @GetMapping(value = "/recipients", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "받을 회원 수", description = "이렇게 보내면 지금 몇 명에게 가는지 셉니다. 누구인지는 알려 주지 않습니다.")
    public Reach recipients(@RequestParam MarketingKind kind, @RequestParam MarketingChannel channel,
                            @RequestParam MarketingAudience audience, @RequestParam(required = false) Integer minLevel,
                            @RequestParam(required = false) Long groupId) {
        return new Reach(reach.count(kind, channel, audience, minLevel, groupId));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "발송 취소", description = "보내기 시작 전만 취소합니다. MARKETING_CANCEL로 감사 기록됩니다.")
    public ResponseEntity<Void> cancel(@PathVariable Long id) {
        marketing.cancel(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/stop")
    @Operation(summary = "발송 중지", description = "보내는 중인 발송을 큐가 다음 회원에서 멈추게 합니다. "
            + "MARKETING_STOP으로 감사 기록됩니다.")
    public ResponseEntity<Void> stop(@PathVariable Long id) {
        marketing.stop(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/recall")
    @Operation(summary = "발송 회수", description = "끝났거나 중지한 알림·쪽지 발송이 보낸 것을 큐가 지웁니다(받은 회원의 "
            + "알림·쪽지에서 사라짐). MARKETING_RECALL로 감사 기록됩니다.")
    public ResponseEntity<Void> recall(@PathVariable Long id) {
        marketing.recall(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "발송 삭제", description = "끝난 발송과 그 실패 기록을 지웁니다. MARKETING_DELETE로 감사 기록됩니다.")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        marketing.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping(value = "/settings", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "발송 설정", description = "공통 아래 문구와 마케팅 동의 2년 안내의 제목·본문입니다.")
    public MarketingSettings.Values settings() {
        return settings.values();
    }

    @PutMapping(value = "/settings", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "발송 설정 저장", description = "하나라도 잘못되면 아무것도 저장하지 않습니다. 바뀐 것만 SITE_SETTING_UPDATE로(키 이름만) "
            + "감사 기록됩니다.")
    public ResponseEntity<Void> settings(@RequestBody MarketingSettings.Values request) {
        settings.save(request);
        return ResponseEntity.noContent().build();
    }

    /** The words of the reminder as they are written now. */
    public record ConsentNoticeRequest(String subject, String body) {
    }

    @PostMapping(value = "/consent-notice/preview", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "마케팅 동의 2년 안내 미리보기", description = "보낸 제목과 본문에 예시 값을 넣어 돌려줍니다. 저장하거나 보내지 않습니다.")
    public MarketingConsentNotice.Text previewConsentNotice(@RequestBody ConsentNoticeRequest request) {
        return settings.preview(request.subject(), request.body());
    }
}
