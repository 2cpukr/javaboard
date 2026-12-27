package com.javaboard.controller.app.point;

import com.javaboard.service.request.CheckedForms;
import com.javaboard.dto.point.PointGiftForm;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.point.PointQueryService;
import com.javaboard.service.point.gift.PointGiftService;
import com.javaboard.service.point.gift.PointGiftSettings;
import com.javaboard.service.request.RequestKeys;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 포인트 선물하기 in the member app, the same as the web's (/my/points/gift): the rules with the member's balance and
 * gifts left, and giving. 404 while gifting or the point system is off.
 */
@RestController
@RequestMapping(value = "/api/v1/me/points/gift", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Points", description = "회원 앱: 포인트 선물하기")
public class AppPointGiftController {

    private final PointGiftService gifts;
    private final PointQueryService points;
    private final CheckedForms forms;
    private final RequestKeys once;

    public AppPointGiftController(PointGiftService gifts, PointQueryService points, CheckedForms forms,
                                  RequestKeys once) {
        this.once = once;
        this.gifts = gifts;
        this.points = points;
        this.forms = forms;
    }

    @GetMapping
    @Operation(summary = "포인트 선물 규칙", description = "내 포인트, 한 번에 보낼 수 있는 범위, 수수료(%, 보내는 사람이 더 냄), "
            + "기간(일)과 그 기간의 횟수(0이면 제한 없음), 남은 횟수(-1이면 제한 없음), 보낼 수 있는 최저 레벨, 메시지를 쓸 때 드는 쪽지 비용")
    public Rules rules(@AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var rules = gifts.requireOpen();
        return new Rules(points.balance(principal.getUserId()).orElse(0L), rules,
                gifts.giftsLeft(principal.getUserId()));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "포인트 선물하기", description = "{\"nickname\": \"...\", \"points\": 1000, \"message\": \"...\"}. "
            + "message(선택, 100자)는 내 이름의 쪽지로 함께 보냄. 받을 수 없는 회원·범위 밖 400, 포인트 부족·레벨 403, 횟수 초과 429." + RequestKeys.DOCS)
    public PointGiftService.Result give(@RequestBody PointGiftForm form,
                                        @RequestHeader(name = RequestKeys.HEADER, required = false) String key,
                                        @AuthenticationPrincipal DatabaseUserPrincipal principal) {
        var checked = forms.checked(form);
        return once.once(principal.getUserId(), key, "gift", PointGiftService.Result.class, () -> gifts.give(
                principal.getUserId(), checked.getNickname(), checked.getPoints(), checked.getMessage()));
    }

    /** The gift rules for the member now. */
    public record Rules(long balance, PointGiftSettings.Rules rules, int giftsLeft) {
    }
}
