package com.javaboard.dto.admin;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One admin account in the admin user list.
 *
 * @param id        {@code admin_users.id}, used by the delete API
 * @param protectedAccount true for SUPER_ADMIN accounts, which cannot be deleted
 * @param nickname the name shown on the site, {@code null} when the account has none yet
 * @param nicknameNeeded whether a nickname still has to be chosen: none yet, or the username used as it
 * @param createdAt creation time formatted as {@code yyyy-MM-dd HH:mm:ss} in the service time zone
 * @param lastLoginAt last form sign-in in the same format, or {@code null} if the account never signed in
 * @param lastLoginIp address of that sign-in
 * @param otpEnabled whether the account has OTP set up (a super administrator may reset it)
 * @param githubLinked whether the account signs in with a GitHub account instead of OTP (reset the same way)
 * @param otpExempt  signs in without OTP even while every administrator must use it
 * @param kind       SUPER (the super administrator), REGISTERED (an account registered as an administrator) or
 *                   APPOINTED (a member made an administrator); the last two are members too
 */
@Schema(description = "관리자 계정")
public record AdminUserView(Long id, String username, String nickname, boolean nicknameNeeded, String email, String role, boolean active,
                            boolean protectedAccount, String createdAt, String lastLoginAt, String lastLoginIp,
                            boolean otpEnabled, boolean githubLinked, boolean otpExempt, String kind) {
}
