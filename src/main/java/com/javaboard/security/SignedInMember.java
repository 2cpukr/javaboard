package com.javaboard.security;

import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/** Who this request is signed in as, for page parts that are not handed the principal. */
public final class SignedInMember {

    private SignedInMember() {
    }

    /** The account's user id; empty for a visitor. */
    public static Optional<Long> id() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                ? Optional.of(principal.getUserId()) : Optional.empty();
    }
}
