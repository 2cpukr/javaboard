package com.javaboard.security;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import com.javaboard.security.otp.OtpPolicy;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

/**
 * Puts {@link LoginAttemptLimiter} in front of the password check, so the sign-in pages and the app's sign-in share
 * one limit. A refused attempt fails with {@link SignInLockedException} before the password is checked, and is not
 * counted again.
 * <p>
 * A sign-in page accepts only its own {@link AccountKind} ({@link SignInDetails}): an account of the other kind fails
 * exactly like a wrong password, counted as a failure and with the same message, so neither the answer nor the
 * attempt limit shows that the password was right or which kind the account is. An administrator that is also a member
 * ({@code AdminRole.alsoMember}) signs in on the member page as a member ({@link DatabaseUserPrincipal#forMemberSide}). An account that must use OTP is
 * refused the same way on a sign-in that names no page ({@link SignInDetails}), which has no OTP step; its failures are
 * cleared only once the second step passes ({@code OtpSignIn.complete}).
 */
public class ThrottledAuthenticationProvider implements AuthenticationProvider {

    private final AuthenticationProvider delegate;
    private final LoginAttemptLimiter limiter;
    private final OtpPolicy otpPolicy;

    public ThrottledAuthenticationProvider(AuthenticationProvider delegate, LoginAttemptLimiter limiter,
                                           OtpPolicy otpPolicy) {
        this.delegate = delegate;
        this.limiter = limiter;
        this.otpPolicy = otpPolicy;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String username = authentication.getName();
        String ipAddress = authentication.getDetails() instanceof WebAuthenticationDetails details
                ? details.getRemoteAddress() : null;
        var locked = limiter.lockRemaining(username, ipAddress);
        if (locked.isPresent()) {
            throw new SignInLockedException(locked.get());
        }
        Authentication result;
        try {
            result = delegate.authenticate(authentication);
        } catch (AuthenticationException e) {
            limiter.recordFailure(username, ipAddress);
            throw e;
        }
        if (result == null) {
            return null;
        }
        // Asked before the member side is taken: both sides are one account with one password and one failure count.
        boolean secondStep = result.getPrincipal() instanceof DatabaseUserPrincipal account && otpPolicy.asksFor(account);
        if (authentication.getDetails() instanceof SignInDetails details && details.accountKind() == AccountKind.MEMBER
                && result.getPrincipal() instanceof DatabaseUserPrincipal principal && principal.isMemberToo()) {
            var member = principal.forMemberSide();
            result = UsernamePasswordAuthenticationToken.authenticated(member, null, member.getAuthorities());
        }
        if (authentication.getDetails() instanceof SignInDetails details && !details.accountKind().matches(result)) {
            limiter.recordFailure(username, ipAddress);
            throw new BadCredentialsException("Bad credentials");
        }
        // A sign-in that names no page has no OTP step, so an account that must use OTP signs in only through its form.
        if (!(authentication.getDetails() instanceof SignInDetails) && secondStep) {
            limiter.recordFailure(username, ipAddress);
            throw new BadCredentialsException("Bad credentials");
        }
        // The password alone does not clear the failures of an account with a second step (OtpPolicy.guards).
        if (!secondStep) {
            limiter.recordSuccess(username, ipAddress);
        }
        return result;
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return delegate.supports(authentication);
    }
}
