package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A member's identifying details as an administrator asked to see them ("개인정보 보기" on the member lists, or opening
 * the edit dialog); every request is written to the admin audit log.
 *
 * @param lastLoginIp address of the last form sign-in, or {@code null}
 * @param lastLoginAt last form sign-in as {@code yyyy-MM-dd HH:mm:ss} in the service time zone, or {@code null}
 * @param createdAt   join time in the same format
 * @param level       the member's level, which the edit dialog changes too
 */
@Schema(description = "회원 정보 조회(감사 로그에 남음)")
public record MemberPrivateInfo(Long id, String username, String nickname, String email, String lastLoginIp,
                                String lastLoginAt, String createdAt, int level) {
}
