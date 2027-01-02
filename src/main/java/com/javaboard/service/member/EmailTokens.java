package com.javaboard.service.member;

import com.javaboard.domain.common.Sha256;
import com.javaboard.domain.member.EmailVerification;
import com.javaboard.domain.member.User;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.member.EmailVerificationRepository;
import com.javaboard.service.system.AdminAlerts;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * One-time links mailed to members ({@code email_verifications}): account recovery and email verification. A link
 * carries 32 random bytes; only their SHA-256 is stored. Issuing a new one spends the account's earlier links of the
 * same purpose, so only the newest works; rows stay a day after they expire so sends can be counted. No link is
 * issued once the account got as many of that purpose today (the storage time zone's day) as it may
 * ({@link MemberMailSettings}). The site as a whole has no limit: administrators are told once a day when it sent
 * {@link MemberMailSettings#dailyAlert()} ({@link AdminAlerts}), and the mails keep going out.
 */
@Component
public class EmailTokens {

    /** Rows are kept this long after they expire (for counting sends), then dropped ({@link EmailTokenCleanup} every night). */
    static final Duration KEPT_AFTER_EXPIRY = Duration.ofDays(1);
    public static final String DAILY_ALERT = "MAIL_DAILY";
    private static final int MAX_TOKEN_LENGTH = 100;
    private static final SecureRandom RANDOM = new SecureRandom();
    static final int CODE_LENGTH = 8;
    private static final String CODE_LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final EmailVerificationRepository verifications;
    private final MemberMailSettings settings;
    private final StorageTimeZone storageTimeZone;
    private final AdminAlerts alerts;
    /** What administrators were last told; a number changed later the same day is watched anew. */
    private final AtomicReference<Told> told = new AtomicReference<>();

    private record Told(Instant day, int number) {
    }

    public EmailTokens(EmailVerificationRepository verifications, MemberMailSettings settings,
                       StorageTimeZone storageTimeZone, AdminAlerts alerts) {
        this.alerts = alerts;
        this.verifications = verifications;
        this.settings = settings;
        this.storageTimeZone = storageTimeZone;
    }

    /**
     * A new link token for the account, valid for {@code lifetime}; empty when one of the same purpose went out within
     * {@code wait}, or the account already got {@code perDay} of it today.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<String> issue(User user, String purpose, String email, Duration lifetime, Duration wait,
                                  int perDay) {
        return issue(user, purpose, email, lifetime, wait, perDay, newToken());
    }

    /**
     * Like {@link #issue} but a short code to type ({@value #CODE_LENGTH} letters and digits without look-alikes,
     * about 40 bits): for codes read from a mail and typed into a page or the app, never for links.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<String> issueCode(User user, String purpose, String email, Duration lifetime, Duration wait,
                                      int perDay) {
        return issue(user, purpose, email, lifetime, wait, perDay, newCode());
    }

    /** A typed code as it was issued: upper case, without spaces or dashes. */
    public static String normalizeCode(String code) {
        return code == null ? null : code.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    private Optional<String> issue(User user, String purpose, String email, Duration lifetime, Duration wait,
                                   int perDay, String token) {
        var now = Instant.now();
        if (verifications.existsByUserAndPurposeAndCreatedAtAfter(user, purpose, now.minus(wait))
                || reachedToday(user, purpose, perDay)) {
            return Optional.empty();
        }
        verifications.deleteExpired(user, purpose, now.minus(KEPT_AFTER_EXPIRY));
        verifications.useAll(user, purpose, now);
        verifications.save(new EmailVerification(user, email, purpose, Sha256.hex(token), now.plus(lifetime)));
        tellAdministrators();
        return Optional.of(token);
    }

    /** Whether the account got as many mails of this purpose today as it may. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean reachedToday(User user, String purpose, int perDay) {
        return issuedSince(user, purpose, startOfToday()) >= perDay;
    }

    /** Once a day, when the mails sent today reach the number administrators want to hear of. */
    private void tellAdministrators() {
        var now = new Told(startOfToday(), settings.dailyAlert());
        if (now.number() == 0 || now.equals(told.get()) || issuedToday() < now.number()) {
            return;
        }
        if (!now.equals(told.getAndSet(now))) {
            alerts.raise(DAILY_ALERT, MemberMailSettings.DAILY_ALERT.key(), "하루 메일 알림 기준 도달", "오늘 인증·찾기·본인 확인 메일을 "
                    + now.number() + "통 보냈습니다. 메일은 계속 나갑니다. 평소보다 많다면 누군가 가입이나 찾기를 되풀이하는 것일 수 있으니, "
                    + "'봇 차단'에서 회원가입·찾기의 봇 확인(Turnstile)을 켜는 것을 살펴보세요. 알림 기준은 '사이트 설정'의 "
                    + MemberMailSettings.DAILY_ALERT.key() + "에서 바꿉니다.");
        }
    }

    /** The unused, unexpired link of this purpose. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<EmailVerification> usable(String token, String purpose) {
        return usable(token, List.of(purpose));
    }

    /** The unused, unexpired link of one of these purposes. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<EmailVerification> usable(String token, Collection<String> purposes) {
        if (token == null || token.isBlank() || token.length() > MAX_TOKEN_LENGTH) {
            return Optional.empty();
        }
        var now = Instant.now();
        return verifications.findByTokenHashAndPurposeIn(Sha256.hex(token), purposes)
                .filter(row -> row.getVerifiedAt() == null && row.getExpiresAt().isAfter(now));
    }

    /** Spends the link; false when another request spent it first. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean use(EmailVerification row) {
        return verifications.use(row.getId(), Instant.now()) == 1;
    }

    /** How long until {@link #issue} gives another one of this purpose, given the same {@code wait}; zero when it would now. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Duration waitLeft(User user, String purpose, Duration wait) {
        var last = verifications.lastIssuedAt(user, purpose);
        var left = last == null ? Duration.ZERO : Duration.between(Instant.now(), last.plus(wait));
        return left.isNegative() ? Duration.ZERO : left;
    }

    /** Whether a link of one of these purposes, mailed to this address, still works. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean live(User user, String email, List<String> purposes) {
        return verifications.existsByUserAndEmailAndPurposeInAndVerifiedAtIsNullAndExpiresAtAfter(user, email, purposes, Instant.now());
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
