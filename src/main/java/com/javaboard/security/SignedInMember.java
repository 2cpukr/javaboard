package com.javaboard.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/** Who this request is signed in as, for page parts that are not handed the account itself. */
public final class SignedInMember {

    private SignedInMember() {
    }

    /** The account's user id; empty for a visitor. */
    public static Optional<Long> id() {
        return id(SecurityContextHolder.getContext().getAuthentication());
    }

    /** The same for a page part that is handed who is signed in. */
    public static Optional<Long> id(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                ? Optional.of(principal.getUserId()) : Optional.empty();
    }
}
