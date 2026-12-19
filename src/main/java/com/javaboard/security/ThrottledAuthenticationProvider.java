package com.javaboard.security;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import com.javaboard.security.otp.OtpPolicy;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

/**
 * Puts {@link LoginAttemptLimiter} in front of the password check, so form login and HTTP Basic share one limit.
 * A refused attempt fails with {@link SignInLockedException} before the password is checked, and is not counted again.
 * A username and password that signed in recently are answered from {@link RecentAuthenticationCache} without
 * another BCrypt check.
 * <p>
 * A sign-in page accepts only its own {@link AccountKind} ({@link SignInDetails}): an account of the other kind fails
 * exactly like a wrong password, counted as a failure and with the same message, so neither the answer nor the
 * attempt limit shows that the password was right or which kind the account is. An administrator that is also a member
 * ({@code AdminRole.alsoMember}) signs in on the member page as a member ({@link DatabaseUserPrincipal#forMemberSide}). An account that must use OTP is
 * refused the same way over HTTP Basic, which has no OTP step.
 */
public class ThrottledAuthenticationProvider implements AuthenticationProvider {

    private final AuthenticationProvider delegate;
    private final LoginAttemptLimiter limiter;
    private final RecentAuthenticationCache recent;
    private final OtpPolicy otpPolicy;

    public ThrottledAuthenticationProvider(AuthenticationProvider delegate, LoginAttemptLimiter limiter,
                                           RecentAuthenticationCache recent, OtpPolicy otpPolicy) {
        this.delegate = delegate;
        this.limiter = limiter;
        this.recent = recent;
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
        var result = recent.find(authentication);
        boolean fresh = result == null;
        if (fresh) {
            try {
                result = delegate.authenticate(authentication);
            } catch (AuthenticationException e) {
                limiter.recordFailure(username, ipAddress);
                throw e;
            }
        }
        if (result == null) {
            return null;
        }
        // Remembered as the account signed in (before the member-side swap below), so the other sign-in page still
        // sees the administrator.
        var signedIn = result;
        if (authentication.getDetails() instanceof SignInDetails details && details.accountKind() == AccountKind.MEMBER
                && result.getPrincipal() instanceof DatabaseUserPrincipal principal && principal.isMemberToo()) {
            var member = principal.forMemberSide();
            result = UsernamePasswordAuthenticationToken.authenticated(member, null, member.getAuthorities());
        }
        if (authentication.getDetails() instanceof SignInDetails details && !details.accountKind().matches(result)) {
            limiter.recordFailure(username, ipAddress);
            throw new BadCredentialsException("Bad credentials");
        }
        // HTTP Basic has no OTP step, so an account that must use OTP signs in only through its form.
        if (!(authentication.getDetails() instanceof SignInDetails)
                && result.getPrincipal() instanceof DatabaseUserPrincipal principal && otpPolicy.asksFor(principal)) {
            limiter.recordFailure(username, ipAddress);
            throw new BadCredentialsException("Bad credentials");
        }
        if (fresh) {
            limiter.recordSuccess(username, ipAddress);
            recent.remember(authentication, signedIn);
        }
        return result;
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return delegate.supports(authentication);
    }
}
