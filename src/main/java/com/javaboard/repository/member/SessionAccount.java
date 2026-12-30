package com.javaboard.repository.member;

import com.javaboard.domain.member.MyBoardsShape;
import java.time.Instant;

import com.javaboard.domain.security.AdminRole;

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
 * @param otpEnabled         whether the account has an OTP app set up (the admin header shows it)
 * @param githubLinked       whether the account has a GitHub account linked as its second sign-in step (the admin
 *                           header shows it)
 * @param adminRole          the role of that active admin row, so a session signed in under another role (changed
 *                           since) is caught; {@code null} when there is none or it was not read
 * @param counters           what every site page shows of the member's row (points, unread counts, nickname icon, one AdSense unit, 내 게시판), so the page need
 *                           not read the row again; {@code null} when it was not read (app tokens)
 * @param menuGranter        whether that admin row may give others menu permissions, so the admin header need not ask
 */
public record SessionAccount(String passwordHash, Long activeAdminUserId, int memberLevel, String username,
                             String nickname, boolean otpEnabled, boolean githubLinked, AdminRole adminRole, Counters counters,
                             boolean menuGranter) {

    /**
     * @param unreadSyncedAt when the unread counts were last counted for real; {@code null}: never, so they are not
     *                       to be shown as they are
     * @param iconFile       the member's nickname icon file, {@code null} for none
     * @param oneAdsense     whether the member chose to see only one AdSense unit on a page
     * @param myBoards       the boards the member picked, as kept ({@code MyBoards}), {@code null} for none
     * @param myBoardsShape  how they are shown, {@code null} until the member chooses
     */
    public record Counters(Long points, int unreadNotifications, int unreadMessages, Instant unreadSyncedAt, String iconFile,
                           boolean oneAdsense, String myBoards, MyBoardsShape myBoardsShape) {
    }

    /** As the session check's query reads it. */
    public SessionAccount(String passwordHash, Long activeAdminUserId, int memberLevel, String username,
                          String nickname, boolean otpEnabled, boolean githubLinked, AdminRole adminRole, Long points,
                          int unreadNotifications, int unreadMessages, Instant unreadSyncedAt, String iconFile,
                          boolean oneAdsense, String myBoards, MyBoardsShape myBoardsShape, boolean menuGranter) {
        this(passwordHash, activeAdminUserId, memberLevel, username, nickname, otpEnabled, githubLinked, adminRole,
                new Counters(points, unreadNotifications, unreadMessages, unreadSyncedAt, iconFile, oneAdsense, myBoards, myBoardsShape), menuGranter);
    }

    public SessionAccount(String passwordHash, Long activeAdminUserId, int memberLevel, String username,
                          String nickname, boolean otpEnabled, boolean githubLinked, AdminRole adminRole) {
        this(passwordHash, activeAdminUserId, memberLevel, username, nickname, otpEnabled, githubLinked, adminRole, null, false);
    }

    public SessionAccount(String passwordHash, Long activeAdminUserId, int memberLevel, String username,
                          String nickname, boolean otpEnabled, boolean githubLinked) {
        this(passwordHash, activeAdminUserId, memberLevel, username, nickname, otpEnabled, githubLinked, null, null, false);
    }

    /** For tests that only care about the session and administrator checks. */
    public SessionAccount(String passwordHash, Long activeAdminUserId) {
        this(passwordHash, activeAdminUserId, 2, "", null, false, false, null, null, false);
    }
}
