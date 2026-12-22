package com.javaboard.service.member;

import com.javaboard.domain.common.Sha256;
import com.javaboard.domain.member.EmailVerification;
import com.javaboard.domain.member.User;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.member.EmailVerificationRepository;
import com.javaboard.service.member.verification.EmailVerificationSettings;
import com.javaboard.service.system.AdminAlerts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * One-time links mailed to members ({@code email_verifications}): account recovery and email verification. A link
 * carries 32 random bytes; only their SHA-256 is stored. Issuing a new one spends the account's earlier links of the
 * same purpose, so only the newest works; rows stay a day after they expire so sends can be counted. No link is
 * issued once the account got {@value #MAX_PER_DAY} of that purpose today, nor once the site sent its daily limit ({@link EmailVerificationSettings#dailyLimit()}, a day of the storage
 * time zone), so a flood of sign-ups or recovery requests cannot spend the mail server's quota or reputation;
 * administrators are told the first time a day that limit is reached ({@link AdminAlerts}).
 */
@Component
public class EmailTokens {

    /** Rows are kept this long after they expire (for counting sends), then dropped ({@link EmailTokenCleanup} every night). */
    static final Duration KEPT_AFTER_EXPIRY = Duration.ofDays(1);
    /**
     * Mails of one purpose an account may get a day (the storage time zone's): enough for a member who asks again and
     * again, also when someone else asked in their name, and far from the site's daily limit.
     */
    public static final int MAX_PER_DAY = 10;
    static final String LIMIT_ALERT = "MAIL_LIMIT";
    private static final int MAX_TOKEN_LENGTH = 100;
    private static final SecureRandom RANDOM = new SecureRandom();
    static final int CODE_LENGTH = 8;
    private static final String CODE_LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private static final Logger log = LoggerFactory.getLogger(EmailTokens.class);

    private final EmailVerificationRepository verifications;
    private final EmailVerificationSettings settings;
    private final StorageTimeZone storageTimeZone;
    private final AdminAlerts alerts;
    /** The day administrators were last told that the daily limit was reached. */
    private final AtomicReference<Instant> alertedDay = new AtomicReference<>();

    public EmailTokens(EmailVerificationRepository verifications, EmailVerificationSettings settings,
                       StorageTimeZone storageTimeZone, AdminAlerts alerts) {
        this.alerts = alerts;
        this.verifications = verifications;
        this.settings = settings;
        this.storageTimeZone = storageTimeZone;
    }

    /**
     * A new link token for the account, valid for {@code lifetime}; empty when one of the same purpose went out within
     * {@code wait}, or the account or the site reached its daily limit.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<String> issue(User user, String purpose, String email, Duration lifetime, Duration wait) {
        return issue(user, purpose, email, lifetime, wait, newToken());
    }

    /**
     * Like {@link #issue} but a short code to type ({@value #CODE_LENGTH} letters and digits without look-alikes,
     * about 40 bits): for codes read from a mail and typed into a page or the app, never for links.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<String> issueCode(User user, String purpose, String email, Duration lifetime, Duration wait) {
        return issue(user, purpose, email, lifetime, wait, newCode());
    }

    /** A typed code as it was issued: upper case, without spaces or dashes. */
    public static String normalizeCode(String code) {
        return code == null ? null : code.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    private Optional<String> issue(User user, String purpose, String email, Duration lifetime, Duration wait, String token) {
        var now = Instant.now();
        if (verifications.existsByUserAndPurposeAndCreatedAtAfter(user, purpose, now.minus(wait)) || reachedToday(user, purpose)) {
            return Optional.empty();
        }
        var limit = settings.dailyLimit();
        if (limit > 0 && verifications.countByCreatedAtAfter(startOfToday()) >= limit) {
            log.warn("The daily mail limit ({}) is reached; no link was sent", limit);
            tellAdministrators(limit);
            return Optional.empty();
        }
        verifications.deleteExpired(user, purpose, now.minus(KEPT_AFTER_EXPIRY));
        verifications.useAll(user, purpose, now);
        verifications.save(new EmailVerification(user, email, purpose, Sha256.hex(token), now.plus(lifetime)));
        return Optional.of(token);
    }

    /** Whether the account got as many mails of this purpose today as it may ({@value #MAX_PER_DAY}). */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean reachedToday(User user, String purpose) {
        return issuedSince(user, purpose, startOfToday()) >= MAX_PER_DAY;
    }

    /** Once a day: until tomorrow no verification or recovery mail goes out, and the pages do not say so. */
    private void tellAdministrators(int limit) {
        var today = startOfToday();
        if (!today.equals(alertedDay.getAndSet(today))) {
            alerts.raise(LIMIT_ALERT, "mail.daily_limit", "하루 메일 발송 한도 도달", "오늘 인증·찾기·본인 확인 메일을 " + limit
                    + "통 보내 하루 발송 한도에 닿았습니다. 내일까지 이 메일들은 나가지 않습니다. 가입이 많은 사이트라면 '메일 설정'에서 한도를 늘리세요.");
        }
    }

    /** The unused, unexpired link of this purpose. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<EmailVerification> usable(String token, String purpose) {
        if (token == null || token.isBlank() || token.length() > MAX_TOKEN_LENGTH) {
            return Optional.empty();
        }
        var now = Instant.now();
        return verifications.findByTokenHashAndPurpose(Sha256.hex(token), purpose)
                .filter(row -> row.getVerifiedAt() == null && row.getExpiresAt().isAfter(now));
    }

    /** Spends the link; false when another request spent it first. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean use(EmailVerification row) {
        return verifications.use(row.getId(), Instant.now()) == 1;
    }

    /** How many links of this purpose the account got since then. */
    @Transactional(propagation = Propagation.MANDATORY)
    public long issuedSince(User user, String purpose, Instant since) {
        return verifications.countByUserAndPurposeAndCreatedAtAfter(user, purpose, since);
    }

    /** How many links of any purpose went out today (all accounts, the storage time zone's day). */
    @Transactional(readOnly = true)
    public long issuedToday() {
        return verifications.countByCreatedAtAfter(startOfToday());
    }

    /** The start of today in the storage time zone. */
    public Instant startOfToday() {
        return LocalDate.now(storageTimeZone.zone()).atStartOfDay(storageTimeZone.zone()).toInstant();
    }

    private static String newCode() {
        var code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(CODE_LETTERS.charAt(RANDOM.nextInt(CODE_LETTERS.length())));
        }
        return code.toString();
    }

    private static String newToken() {
        var bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
