package com.javaboard.security.otp;

import com.bastiaanjansen.otp.HMACAlgorithm;
import com.bastiaanjansen.otp.HOTPGenerator;
import com.bastiaanjansen.otp.SecretGenerator;
import com.bastiaanjansen.otp.TOTPGenerator;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.QRCodeWriter;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.OptionalLong;
import java.util.regex.Pattern;

/**
 * Time-based one-time codes (TOTP, RFC 6238: SHA-1, 6 digits, 30 seconds), the kind every authenticator app (the
 * iPhone Passwords app, Google Authenticator, …) shows. A code is accepted one step before or after the current one
 * for clock drift; the caller remembers the step it matched so that the code is not accepted again. The codes and the
 * setup address come from otp-java (design review 05, R04), the QR picture from ZXing core drawn by the JDK (R05);
 * the drift window and the reuse check stay here.
 */
@Component
public class TotpCodes {

    public static final int PERIOD_SECONDS = 30;
    public static final int DIGITS = 6;
    private static final Pattern CODE = Pattern.compile("\\d{" + DIGITS + "}");
    /** Pixels of a side of the setup QR code. */
    static final int QR_SIZE = 200;

    /** A new random secret (32 Base32 characters, 160 bits). */
    public String newSecret() {
        return new String(SecretGenerator.generate(160), StandardCharsets.US_ASCII);
    }

    public static long step(Instant time) {
        return time.getEpochSecond() / PERIOD_SECONDS;
    }

    /** Whether {@code typed} looks like a code (six digits, spaces ignored). */
    public static boolean looksLikeCode(String typed) {
        return typed != null && CODE.matcher(typed.replace(" ", "")).matches();
    }

    /** The step {@code typed} is the code of, within one step of {@code now}; empty when it matches none. */
    public OptionalLong matchingStep(String secret, String typed, Instant now) {
        if (!looksLikeCode(typed)) {
            return OptionalLong.empty();
        }
        var given = typed.replace(" ", "").getBytes(StandardCharsets.US_ASCII);
        long current = step(now);
        for (long candidate = current - 1; candidate <= current + 1; candidate++) {
            if (MessageDigest.isEqual(code(secret, candidate).getBytes(StandardCharsets.US_ASCII), given)) {
                return OptionalLong.of(candidate);
            }
        }
        return OptionalLong.empty();
    }

    /**
     * The code of a step, in ASCII digits whatever the server's language: the library formats it with the JVM's default
     * locale, which on some (Arabic, Persian, …) gives other digits that never match what the app shows (design
     * review 06).
     */
    public String code(String secret, long step) {
        var digits = hotp(secret).generate(step);
        var ascii = new StringBuilder(digits.length());
        digits.codePoints().forEach(digit -> ascii.append((char) ('0' + Character.digit(digit, 10))));
        return ascii.toString();
    }

    /**
     * SHA-1 is what every authenticator app takes (some ignore any other) and what the saved secrets were set up with;
     * otp-java marks it deprecated to steer new uses to SHA-256, which would make every administrator set OTP up again.
     */
    @SuppressWarnings("deprecation")
    private static HOTPGenerator hotp(String secret) {
        return new HOTPGenerator.Builder(secret.getBytes(StandardCharsets.US_ASCII))
                .withPasswordLength(DIGITS).withAlgorithm(HMACAlgorithm.SHA1).build();
    }

    /** The QR code an authenticator app scans, as a {@code data:} image (allowed by the page's img-src). */
    public String qrImage(String issuer, String account, String secret) {
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(qrPng(setupAddress(issuer, account, secret)));
    }

    /** The {@code otpauth://totp/...} address of the secret (SHA-1, six digits, 30 seconds; see {@link #hotp}). */
    @SuppressWarnings("deprecation")
    String setupAddress(String issuer, String account, String secret) {
        var totp = new TOTPGenerator.Builder(secret.getBytes(StandardCharsets.US_ASCII))
                .withHOTPGenerator(hotp -> hotp.withPasswordLength(DIGITS).withAlgorithm(HMACAlgorithm.SHA1))
                .withPeriod(Duration.ofSeconds(PERIOD_SECONDS)).build();
        try {
            return totp.getURI(issuer, account).toString();
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Could not make the OTP setup address", e);
        }
    }

    private static byte[] qrPng(String text) {
        try {
            var matrix = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, QR_SIZE, QR_SIZE,
                    Map.of(EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name()));
            var image = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
            for (int y = 0; y < matrix.getHeight(); y++) {
                for (int x = 0; x < matrix.getWidth(); x++) {
                    image.setRGB(x, y, matrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
                }
            }
            var png = new ByteArrayOutputStream();
            ImageIO.write(image, "png", png);
            return png.toByteArray();
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("Could not draw the OTP QR code", e);
        }
    }
}
