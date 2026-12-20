package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A member's identifying details as an administrator asked to see them ("정보 조회" on the member lists, or opening
 * the edit dialog); every request is written to the admin audit log.
 *
 * @param lastLoginIp address of the last form sign-in, or {@code null}
 */
@Schema(description = "회원 정보 조회(감사 로그에 남음)")
public record MemberPrivateInfo(Long id, String username, String nickname, String email, String lastLoginIp) {
}
