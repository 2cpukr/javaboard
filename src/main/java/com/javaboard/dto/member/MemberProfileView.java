package com.javaboard.dto.member;

/**
 * What the member's page shows about the signed-in member.
 *
 * @param hasPassword          false for an account made through SNS sign-up until the member sets a password
 * @param usernameChangeable   whether the username was generated at SNS sign-up and may still be changed (once)
 * @param iconUrl              where the member's nickname icon is shown from, {@code null} for none
 * @param iconBanned           an administrator took nickname icons away from the member
 * @param nicknameChangeableAt when the nickname may be changed again (as the site shows times), {@code null} when it may
 *                             now ({@code NicknameChangeLimit})
 */
public record MemberProfileView(String username, String nickname, String email, String joinedAt, boolean hasPassword,
                                boolean usernameChangeable, String iconUrl, boolean iconBanned,
                                String nicknameChangeableAt) {
}
