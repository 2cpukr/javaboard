package com.javaboard.security.otp;

import com.javaboard.repository.member.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * An account's stored OTP: the encrypted secret with the step of the last accepted code. Checks what someone typed at
 * the OTP step: a six-digit code from their app, each code once (its step must be later than the last accepted one).
 * The user row is locked while checking, so two requests cannot both pass with one code. There are no recovery codes
 * (user decision 2026-12-20: kept codes can be stolen); a lost phone is an OTP reset by a super administrator, or
 * {@code JAVABOARD_OTP_DISABLED} on the server for the last super administrator.
 */
@Service
public class OtpCredentials {

    public enum Result { CODE, WRONG }

    private static final Logger log = LoggerFactory.getLogger(OtpCredentials.class);

    private final UserRepository users;
    private final OtpSecretCipher cipher;
    private final TotpCodes totp;

    public OtpCredentials(UserRepository users, OtpSecretCipher cipher, TotpCodes totp) {
        this.users = users;
        this.cipher = cipher;
        this.totp = totp;
    }

    /** Whether the account has OTP set up. */
    @Transactional(readOnly = true)
    public boolean enrolled(long userId) {
        return users.findById(userId).map(user -> Boolean.TRUE.equals(user.getTotpEnabled())).orElse(false);
    }

    @Transactional
    public Result verify(long userId, String typed) {
        var user = users.findForOtp(userId)
                .filter(found -> Boolean.TRUE.equals(found.getTotpEnabled()) && found.getTotpSecretEnc() != null)
                .orElse(null);
        if (user == null || !cipher.available() || !TotpCodes.looksLikeCode(typed)) {
            return Result.WRONG;
        }
        String secret;
        try {
            secret = cipher.decrypt(userId, user.getTotpSecretEnc());
        } catch (IllegalStateException e) {
            // Saved under another key (the key was replaced or lost): no code can match until it is reset.
            log.warn("The OTP secret of user id {} does not decrypt with JAVABOARD_OTP_ENCRYPTION_KEY", userId);
            return Result.WRONG;
        }
        var step = totp.matchingStep(secret, typed, Instant.now());
        if (step.isEmpty() || (user.getTotpLastStep() != null && step.getAsLong() <= user.getTotpLastStep())) {
            return Result.WRONG;
        }
        user.useTotpStep(step.getAsLong());
        return Result.CODE;
    }

    /** Saves a checked secret (encrypted), replacing any earlier one. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(long userId, String secret, long step) {
        users.findForOtp(userId).orElseThrow().enableTotp(cipher.encrypt(userId, secret), step);
    }

    /** Forgets the account's OTP. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void clear(long userId) {
        users.findForOtp(userId).orElseThrow().disableTotp();
    }

    /** Forgets the account's second sign-in step, OTP or GitHub (a super administrator's reset). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void clearAll(long userId) {
        var user = users.findForOtp(userId).orElseThrow();
        user.disableTotp();
        user.unlinkGithub();
    }
}
