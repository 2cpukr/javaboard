package com.javaboard.dto.member;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One withdrawn member in the admin withdrawn-member list, masked like {@link MemberView}.
 *
 * @param id          {@code users.id}
 * @param createdAt   join time formatted as {@code yyyy-MM-dd HH:mm:ss} in the service time zone
 * @param withdrawnAt withdrawal time in the same format, or {@code null} when it was not recorded
 * @param lastLoginAt last form sign-in in the same format, or {@code null} if the member never signed in
 * @param lastLoginIp address of that sign-in
 * @param purgeDay    the day it is purged for good ({@code yyyy-MM-dd}), or {@code null} when it is not purged by itself
 */
@Schema(description = "탈퇴 회원")
public record WithdrawnMemberView(Long id, String username, String nickname, String email,
                                  String createdAt, String withdrawnAt, String lastLoginAt, String lastLoginIp,
                                  String purgeDay) {
}
