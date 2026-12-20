package com.javaboard.security;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.service.member.level.MemberLevels;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/**
 * Messages ({@code /messages/**}, the app's {@code /api/v1/messages}): members and administrator accounts send and
 * receive them, except the top administrator ({@link AdminRole#SUPER_ADMIN}), who has none (user decision,
 * 2026-12-19), and level-1 members, who are treated like visitors and may not open them at all (user decision
 * 2026-12-20, {@code MessageLevelInterceptor}; the messages they receive wait until their level is raised). Pages use {@link #usesMessages} for the ✉
 * link and the member menu's "쪽지 보내기".
 */
@Component
public class MessageAuthorizationManager implements AuthorizationManager<RequestAuthorizationContext> {

    @Override
    public AuthorizationDecision authorize(Supplier<? extends Authentication> authentication,
                                           RequestAuthorizationContext context) {
        var current = authentication.get();
        return new AuthorizationDecision(current != null && current.isAuthenticated() && hasMessageBox(current));
    }

    /**
     * Whether this signed-in account has messages: a member or an administrator who is not the top administrator,
     * not at level 1 (the level this request's sign-in check read, {@link CheckedAccount}; no extra query).
     */
    public static boolean usesMessages(Authentication authentication) {
        return hasMessageBox(authentication) && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && CheckedAccount.of(principal.getUserId())
                .map(account -> account.memberLevel() > MemberLevels.VISITOR).orElse(true);
    }

    /**
     * Whether the account has a message box at all (not the top administrator). Level-1 members have one but may not
     * open it: {@code MessageLevelInterceptor} refuses them with a message rather than a bare 403.
     */
    private static boolean hasMessageBox(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal
                && authentication.getAuthorities().stream()
                .noneMatch(authority -> AdminRole.SUPER_ADMIN.authority().equals(authority.getAuthority()));
    }
}
