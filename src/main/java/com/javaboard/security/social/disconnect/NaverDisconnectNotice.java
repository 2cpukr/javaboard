package com.javaboard.security.social.disconnect;

import com.javaboard.security.social.SocialProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

/**
 * 네이버 로그인 연결 끊기 알림 (Naver's login guide, 4.4): the person's id encrypted (AES-128/CBC, its first 16 bytes the
 * IV) and the whole signed (HMAC-SHA256), both with the MD5 of the client secret as Naver prescribes. A notice older
 * than {@link #TOLERANCE} is refused, so one caught on its way cannot be sent again later. It expects 204 and never
 * sends a notice twice.
 */
@Component
class NaverDisconnectNotice implements DisconnectNotice {

    static final Duration TOLERANCE = Duration.ofMinutes(5);
    private static final int IV_LENGTH = 16;

    private final SocialProperties.Provider settings;

    NaverDisconnectNotice(SocialProperties properties) {
        this.settings = properties.provider(provider());
    }

    @Override
    public String provider() {
        return "naver";
    }

    @Override
    public boolean configured() {
        return SocialProperties.Provider.allSet(settings.clientId(), settings.clientSecret());
    }

    @Override
    public Optional<Ended> read(HttpServletRequest request) {
        var clientId = request.getParameter("clientId");
        var user = request.getParameter("encryptUniqueId");
        var time = request.getParameter("timestamp");
        var signature = request.getParameter("signature");
        if (user == null || signature == null || !settings.clientId().equals(clientId) || !recent(time)) {
            return Optional.empty();
        }
        try {
            var key = MessageDigest.getInstance("MD5").digest(settings.clientSecret().getBytes(StandardCharsets.UTF_8));
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            var expected = mac.doFinal("clientId=%s&encryptUniqueId=%s&timestamp=%s".formatted(clientId, user, time)
                    .getBytes(StandardCharsets.UTF_8));
            return MessageDigest.isEqual(expected, decode(signature)) ? Optional.of(Ended.now(decrypt(decode(user), key))) : Optional.empty();
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static boolean recent(String time) {
        try {
            return Duration.between(Instant.ofEpochSecond(Long.parseLong(time)), Instant.now()).abs().compareTo(TOLERANCE) <= 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Base64 in either alphabet: Naver writes the URL-safe one. */
    private static byte[] decode(String text) {
        return Base64.getUrlDecoder().decode(text.replace('+', '-').replace('/', '_'));
    }

    private static String decrypt(byte[] sealed, byte[] key) throws GeneralSecurityException {
        if (sealed.length <= IV_LENGTH) {
            throw new IllegalArgumentException("too short");
        }
        var cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(sealed, 0, IV_LENGTH));
        return new String(cipher.doFinal(sealed, IV_LENGTH, sealed.length - IV_LENGTH), StandardCharsets.UTF_8);
    }

    @Override
    public HttpStatus received() {
        return HttpStatus.NO_CONTENT;
    }
}
