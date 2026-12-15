package com.javaboard.security.otp;

import com.javaboard.security.LockPeriod;
import com.javaboard.security.LoginAttemptLimiter;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.SecurityFailureAuditor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Wrong codes at the OTP step count like wrong passwords: each one is a sign-in failure for the account and address
 * ({@link LoginAttemptLimiter}, so the usual lock applies) and a security audit row ({@code LOGIN_FAILURE}, reason
 * {@value #REASON}). After {@value #MAX_FAILURES} wrong codes the waiting sign-in is dropped and the password is asked
 * again.
 */
@Component
public class OtpSignInAttempts {

    public static final int MAX_FAILURES = 5;
    static final String REASON = "OTP_INVALID";

    private final OtpSignIn signIn;
    private final LoginAttemptLimiter limiter;
    private final SecurityFailureAuditor auditor;

    public OtpSignInAttempts(OtpSignIn signIn, LoginAttemptLimiter limiter, SecurityFailureAuditor auditor) {
        this.signIn = signIn;
        this.limiter = limiter;
        this.auditor = auditor;
    }

    /** Minutes left while sign-in for this account from this address is locked; the waiting sign-in is dropped then. */
    public Optional<Long> lockedMinutes(HttpServletRequest request, OtpSignIn.Pending pending) {
        var locked = limiter.lockRemaining(pending.authentication().getName(), request.getRemoteAddr());
        locked.ifPresent(remaining -> signIn.drop(request));
        return locked.map(LockPeriod::minutes);
    }

    /** Records a wrong code; whether the waiting sign-in may try again (false: dropped). */
    public boolean wrongCode(HttpServletRequest request, OtpSignIn.Pending pending) {
        limiter.recordFailure(pending.authentication().getName(), request.getRemoteAddr());
        auditor.recordLoginFailure(request.getRequestURI(), REASON, request.getRemoteAddr(),
                SecurityFailureAuditor.userAgent(request),
                pending.authentication().getPrincipal() instanceof DatabaseUserPrincipal account ? account.getUserId() : null);
        if (signIn.failed(request, pending) >= MAX_FAILURES) {
            signIn.drop(request);
            return false;
        }
        return true;
    }
}
