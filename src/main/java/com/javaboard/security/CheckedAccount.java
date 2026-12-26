package com.javaboard.security;

import com.javaboard.repository.member.SessionAccount;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.Optional;

/**
 * The signed-in ACTIVE account as this request's session check read it ({@link SessionAccountGuard}), so the page
 * header ({@code MemberCardService}) and the permission check ({@code MemberAclService}) need not read the user again.
 * Only for the request that read it: a change saved by another request shows from the next one.
 *
 * @param nickname   the profile nickname, {@code null} for accounts without a profile
 * @param otpEnabled   whether the account has an OTP app set up (the admin header shows it)
 * @param githubLinked whether the account has a GitHub account linked as its second step (the admin header shows it)
 * @param counters   the row's points and unread counts as read then, for the page header; {@code null} when the
 *                   check did not read them
 * @param menuGranter whether the account is an administrator who may give others menu permissions
 */
public record CheckedAccount(Long userId, int memberLevel, String username, String nickname, boolean otpEnabled,
                             boolean githubLinked, SessionAccount.Counters counters, boolean menuGranter) {

    public CheckedAccount(Long userId, int memberLevel, String username, String nickname, boolean otpEnabled,
                          boolean githubLinked) {
        this(userId, memberLevel, username, nickname, otpEnabled, githubLinked, null, false);
    }

    private static final String ATTRIBUTE = CheckedAccount.class.getName();

    public static void remember(HttpServletRequest request, Long userId, SessionAccount account) {
        request.setAttribute(ATTRIBUTE, new CheckedAccount(userId, account.memberLevel(), account.username(),
                account.nickname(), account.otpEnabled(), account.githubLinked(), account.counters(),
                account.menuGranter()));
    }

    /** What this request's session check read of the user; empty when it did not run (app tokens, outside requests). */
    public static Optional<CheckedAccount> of(Long userId) {
        var attributes = RequestContextHolder.getRequestAttributes();
        if (attributes == null || userId == null) {
            return Optional.empty();
        }
        return attributes.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST) instanceof CheckedAccount account
                && account.userId().equals(userId) ? Optional.of(account) : Optional.empty();
    }

    /**
     * The points and unread counts this request's session check read with the account; empty when it did not read
     * them, so the caller asks the database itself.
     */
    public static Optional<SessionAccount.Counters> countersOf(Long userId) {
        return of(userId).map(CheckedAccount::counters);
    }
}
