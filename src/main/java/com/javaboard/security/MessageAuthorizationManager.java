package com.javaboard.security;

import com.javaboard.domain.security.AdminRole;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/**
 * Messages ({@code /messages/**}): members and administrator accounts send and receive them, except the top
 * administrator ({@link AdminRole#SUPER_ADMIN}), who has none (user decision, 2026-12-19). Pages use
 * {@link #usesMessages} for the ✉ link and the member menu's "쪽지 보내기".
 */
@Component
public class MessageAuthorizationManager implements AuthorizationManager<RequestAuthorizationContext> {

    @Override
    public AuthorizationDecision authorize(Supplier<? extends Authentication> authentication,
                                           RequestAuthorizationContext context) {
        var current = authentication.get();
        return new AuthorizationDecision(current != null && current.isAuthenticated() && usesMessages(current));
    }

    /** Whether this signed-in account has messages: a member or an administrator who is not the top administrator. */
    public static boolean usesMessages(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal
                && authentication.getAuthorities().stream()
                .noneMatch(authority -> AdminRole.SUPER_ADMIN.authority().equals(authority.getAuthority()));
    }
}
