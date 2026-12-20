package com.javaboard.repository.member;

/**
 * What a signed-in session needs to know about its ACTIVE user on each request, read in one query: the session check,
 * the administrator check, and what the page shows and the permission check needs of the account, so those need not
 * read the user again.
 *
 * @param passwordHash       the current password hash, {@code ""} while the account has none (SNS sign-up)
 * @param activeAdminUserId  the user's active ADMIN or SUPER_ADMIN {@code admin_users.id}, or {@code null}
 * @param memberLevel        the member level
 * @param username           the username
 * @param nickname           the profile nickname, {@code null} for accounts without a profile (e.g. the seeded admin)
 * @param otpEnabled         whether the account has a second sign-in step (OTP or GitHub; the admin header shows it)
 */
public record SessionAccount(String passwordHash, Long activeAdminUserId, int memberLevel, String username,
                             String nickname, boolean otpEnabled) {

    /** For tests that only care about the session and administrator checks. */
    public SessionAccount(String passwordHash, Long activeAdminUserId) {
        this(passwordHash, activeAdminUserId, 2, "", null, false);
    }
}
