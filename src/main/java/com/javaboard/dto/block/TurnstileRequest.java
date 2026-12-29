package com.javaboard.dto.block;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "Cloudflare Turnstile 설정 저장 요청")
public record TurnstileRequest(
        @Schema(description = "사용 여부. 켜려면 사이트 키와 비밀 키가 있어야 합니다.") boolean enabled,
        @Size(max = 200, message = "사이트 키는 200자까지 입력할 수 있습니다.")
        @Schema(description = "Cloudflare에서 받은 사이트 키", example = "0x4AAAAAAA...")
        String siteKey,
        @Size(max = 200, message = "비밀 키는 200자까지 입력할 수 있습니다.")
        @Schema(description = "Cloudflare에서 받은 비밀 키. 비우면 저장된 키를 그대로 둡니다(저장된 키는 다시 보이지 않음).")
        String secretKey,
        @NotNull(message = "확인할 곳을 보내세요(없으면 빈 목록).")
        @Schema(description = "확인할 곳: SITE(사이트 첫 방문, 비회원만), SITE_ALL(사이트 첫 방문, 회원도), REGISTER, LOGIN, FIND_ACCOUNT, ADMIN_LOGIN, WRITE, GUEST_INQUIRY(비회원 상담 문의)", example = "[\"REGISTER\",\"LOGIN\"]")
        List<String> places,
        @Schema(description = "통과한 IP+브라우저를 다시 확인할 시간(1~720시간)", example = "24") int passHours,
        @NotNull(message = "확인 없이 통과할 User-Agent를 보내세요(없으면 빈 문자열).")
        @Size(max = 6000, message = "확인 없이 통과할 User-Agent는 6,000자까지 입력할 수 있습니다.")
        @Schema(description = "사이트 첫 방문 확인 없이 통과할 User-Agent(검색 엔진), 한 줄에 하나", example = "Googlebot\nYeti")
        String exemptAgents,
        @Schema(description = "Cloudflare가 응답하지 않을 때 짧게 통과시킬 곳. 고르지 않은 곳은 '잠시 후 다시 시도'를 안내합니다. "
                + "보내지 않으면 저장된 값을 그대로 둡니다.", example = "[\"SITE\",\"LOGIN\",\"FIND_ACCOUNT\",\"WRITE\"]")
        List<String> failOpenPlaces,
        @Schema(description = "장애 때 준 통과를 다시 확인할 시간(1~180분). 보내지 않으면 저장된 값을 그대로 둡니다.", example = "10")
        Integer failOpenMinutes,
        @Schema(description = "접속이 몰려 바쁠 때만 사이트 첫 방문 확인. 보내지 않으면 저장된 값을 그대로 둡니다.", example = "true")
        Boolean siteWhenBusy
) {
}
