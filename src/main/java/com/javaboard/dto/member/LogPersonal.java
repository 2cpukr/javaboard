package com.javaboard.dto.member;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The personal values of one row of a log screen, whole: the member's username and the IP address, {@code null} where
 * the row has none. {@code memberId} is only for the audit log and the limit ({@code LogPersonalViewService}).
 */
@Schema(description = "로그 한 줄의 가려진 값. 없는 값은 null")
public record LogPersonal(@JsonIgnore Long memberId, @Schema(description = "회원 아이디") String username,
                          @Schema(description = "IP 주소") String ip) {
}
