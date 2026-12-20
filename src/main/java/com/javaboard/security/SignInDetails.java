package com.javaboard.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.AuthenticationDetailsSource;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

import java.io.Serial;
import java.util.Objects;

/**
 * The details of a sign-in form's attempt: the client address, as usual, and which {@link AccountKind} the page
 * accepts. Every sign-in (the two pages, the app) carries these; an attempt with plain {@link WebAuthenticationDetails}
 * would accept either kind and is refused for an account that must use OTP.
 */
public final class SignInDetails extends WebAuthenticationDetails {

    @Serial
    private static final long serialVersionUID = 1L;

    private final AccountKind accountKind;

    private SignInDetails(HttpServletRequest request, AccountKind accountKind) {
        super(request);
        this.accountKind = accountKind;
    }

    /** Details for the sign-in page of {@code accountKind}. */
    public static AuthenticationDetailsSource<HttpServletRequest, SignInDetails> source(AccountKind accountKind) {
        return request -> new SignInDetails(request, accountKind);
    }

    public AccountKind accountKind() {
        return accountKind;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof SignInDetails details && super.equals(other) && accountKind == details.accountKind;
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), accountKind);
    }
}
