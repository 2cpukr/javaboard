package com.javaboard.dto.member;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The personal values of one row of a log screen, whole: what the screen shows masked of the member (nickname or
 * username) and the IP address, {@code null} for what the row does not show. {@code memberId} is only for the audit
 * log and the limit ({@code LogPersonalViewService}).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "로그 한 줄의 가려진 값. 그 줄에 없는 값은 빠집니다")
public record LogPersonal(@JsonIgnore Long memberId, @Schema(description = "닉네임") String nickname,
                          @Schema(description = "회원 아이디") String username, @Schema(description = "IP 주소") String ip) {

    /** A row that shows a nickname. */
    public static LogPersonal named(Long memberId, String nickname, String ip) {
        return new LogPersonal(memberId, nickname, null, ip);
    }

    /** A row that shows a username. */
    public static LogPersonal signedIn(Long memberId, String username, String ip) {
        return new LogPersonal(memberId, null, username, ip);
    }
}
