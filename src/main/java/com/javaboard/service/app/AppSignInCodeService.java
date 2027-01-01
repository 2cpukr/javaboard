package com.javaboard.service.app;

import com.javaboard.service.system.JobLabel;
import com.javaboard.domain.app.AppSignInCode;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.app.AppSignInCodeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The one-time codes that hand an SNS sign-in finished in the app's browser to the app, PKCE style (RFC 7636, S256):
 * the app starts with a challenge, the SHA-256 (Base64URL) of a secret verifier it keeps; the browser comes back to
 * the app with a code; the app trades the code and the verifier for tokens. A code works once (a wrong verifier uses
 * it up too) and only for {@value #MINUTES} minutes, so a code caught by another app is worth nothing.
 */
@Service
public class AppSignInCodeService {

    static final long MINUTES = 3;
    public static final String INVALID = "SNS 로그인이 만료되었습니다. 다시 시도해 주세요.";
    public static final String LINK_EXPIRED = "SNS 연동 요청이 만료되었습니다. 앱에서 다시 시작해 주세요.";
    private static final String LINK = "link:";
    private static final Pattern CHALLENGE = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final Logger log = LoggerFactory.getLogger(AppSignInCodeService.class);

    /** Whom a code was for, and the SNS they signed in with. */
    public record Redeemed(Long userId, String provider) {
    }

    private final AppSignInCodeRepository codes;

    public AppSignInCodeService(AppSignInCodeRepository codes) {
        this.codes = codes;
    }

    /** Whether {@code challenge} has the form of an S256 challenge (43 Base64URL characters). */
    public static boolean validChallenge(String challenge) {
        return challenge != null && CHALLENGE.matcher(challenge).matches();
    }

    /** A new code for the member who just finished signing in with the SNS {@code provider}, started with {@code challenge}. */
    @Transactional
    public String issue(Long userId, String provider, String challenge) {
        if (!validChallenge(challenge)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, INVALID);
        }
        var code = AppSecrets.newSecret();
        codes.save(new AppSignInCode(userId, provider, AppSecrets.hash(code), challenge, Instant.now().plus(Duration.ofMinutes(MINUTES))));
        return code;
    }

    /** The member a code was issued for, when the verifier matches its challenge; the code is used up either way. */
    @Transactional(noRollbackFor = BusinessException.class)
    public Redeemed redeem(String code, String verifier) {
        var found = codes.findByCodeHash(AppSecrets.hash(code))
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, INVALID));
        codes.delete(found);
        if (!Instant.now().isBefore(found.getExpiresAt()) || !matches(verifier, found.getChallenge())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, INVALID);
        }
        return new Redeemed(found.getUserId(), found.getSignInMethod());
    }

    /**
     * A one-time ticket for the app's browser to link an SNS account to {@code userId} ({@code /app/social/<provider>/link}):
     * the browser has no sign-in of its own, so the ticket names the member, for {@value #MINUTES} minutes and once.
     * Kept as a code whose challenge is {@code link:<provider>}, which no S256 verifier can match.
     */
    @Transactional
    public String issueLink(Long userId, String provider) {
        return issueTicket(userId, LINK + provider, Duration.ofMinutes(MINUTES));
    }

    /** The member a link ticket was issued for, without using it up: the page that asks before linking names them. */
    @Transactional(readOnly = true)
    public Long linkMember(String ticket, String provider) {
        return Optional.ofNullable(ticket).flatMap(given -> codes.look(AppSecrets.hash(given)))
                .filter(found -> good(found, LINK + provider)).map(AppSignInCode::getUserId)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, LINK_EXPIRED));
    }

    /** The member a link ticket was issued for, for this provider; used up either way. */
    @Transactional(noRollbackFor = BusinessException.class)
    public Long takeLink(String ticket, String provider) {
        return takeTicket(ticket, LINK + provider)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, LINK_EXPIRED));
    }

    /**
     * A one-time ticket naming {@code userId} for one use ({@code kind}, kept as the challenge, which no S256 verifier
     * can match since it is not 43 Base64URL characters), for {@code lifetime}.
     */
    @Transactional
    public String issueTicket(Long userId, String kind, Duration lifetime) {
        var ticket = AppSecrets.newSecret();
        codes.save(new AppSignInCode(userId, null, AppSecrets.hash(ticket), kind, Instant.now().plus(lifetime)));
        return ticket;
    }

    /** The member a ticket of this kind was issued for while it has not run out; a found ticket is used up either way. */
    @Transactional(noRollbackFor = BusinessException.class)
    public Optional<Long> takeTicket(String ticket, String kind) {
        var found = find(ticket);
        found.ifPresent(codes::delete);
        return found.filter(code -> good(code, kind)).map(AppSignInCode::getUserId);
    }

    private Optional<AppSignInCode> find(String ticket) {
        return ticket == null || ticket.isBlank() ? Optional.empty() : codes.findByCodeHash(AppSecrets.hash(ticket));
    }

    private static boolean good(AppSignInCode code, String kind) {
        return Instant.now().isBefore(code.getExpiresAt()) && code.getChallenge().equals(kind);
    }

    /** Drops codes nobody traded. */
    @JobLabel("만료된 앱 SNS 로그인 코드 지우기")
    @Scheduled(fixedDelayString = "${javaboard.app.cleanup-interval:6h}", initialDelayString = "${javaboard.app.cleanup-delay:10m}")
    @Transactional
    public void deleteExpired() {
        int deleted = codes.deleteExpired(Instant.now());
        if (deleted > 0) {
            log.info("Deleted {} unused app SNS sign-in codes", deleted);
        }
    }

    /** S256: Base64URL (no padding) of the verifier's SHA-256 equals the challenge. */
    public static boolean matches(String verifier, String challenge) {
        if (verifier == null || verifier.length() < 43 || verifier.length() > 128) {
            return false;
        }
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
            var expected = Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                    challenge.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }
}
