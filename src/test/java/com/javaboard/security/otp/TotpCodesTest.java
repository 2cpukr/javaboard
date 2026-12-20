package com.javaboard.security.otp;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class TotpCodesTest {

    /** RFC 6238 test secret "12345678901234567890" in Base32. */
    private static final String SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    private final TotpCodes totp = new TotpCodes();

    @Test
    void codesFollowRfc6238AndAcceptOneStepOfDrift() {
        // RFC 6238 appendix B, SHA-1 at T = 59 s: 94287082, of which an app shows the last six digits.
        assertThat(totp.code(SECRET, TotpCodes.step(Instant.ofEpochSecond(59)))).isEqualTo("287082");

        var now = Instant.ofEpochSecond(1_111_111_109L);
        long step = TotpCodes.step(now);
        assertThat(totp.matchingStep(SECRET, totp.code(SECRET, step), now)).hasValue(step);
        assertThat(totp.matchingStep(SECRET, totp.code(SECRET, step - 1), now)).hasValue(step - 1);
        assertThat(totp.matchingStep(SECRET, totp.code(SECRET, step + 1), now)).hasValue(step + 1);
        assertThat(totp.matchingStep(SECRET, totp.code(SECRET, step + 2), now)).isEmpty();
        assertThat(totp.matchingStep(SECRET, "12345", now)).isEmpty();
        assertThat(totp.matchingStep(SECRET, null, now)).isEmpty();
    }

    /** RFC 6238 appendix B, SHA-1: the last six digits of each eight-digit value. */
    @Test
    void allTheRfc6238Sha1ValuesMatch() {
        long[] times = {59L, 1_111_111_109L, 1_111_111_111L, 1_234_567_890L, 2_000_000_000L, 20_000_000_000L};
        String[] codes = {"287082", "081804", "050471", "005924", "279037", "353130"};
        for (int i = 0; i < times.length; i++) {
            assertThat(totp.code(SECRET, TotpCodes.step(Instant.ofEpochSecond(times[i])))).as("T=" + times[i])
                    .isEqualTo(codes[i]);
        }
    }

    /** A server whose language writes other digits still makes the codes authenticator apps show (design review 06). */
    @Test
    void codesAreAsciiDigitsWhateverTheServersLanguage() {
        var original = Locale.getDefault(Locale.Category.FORMAT);
        var now = Instant.ofEpochSecond(59);
        try {
            for (var tag : new String[]{"ko-KR", "en-US", "ar-EG", "fa-IR", "hi-IN-u-nu-deva", "th-TH-u-nu-thai"}) {
                Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag(tag));
                assertThat(totp.code(SECRET, TotpCodes.step(now))).as(tag).isEqualTo("287082");
                assertThat(totp.matchingStep(SECRET, "287082", now)).as(tag).hasValue(TotpCodes.step(now));
            }
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, original);
        }
    }

    /**
     * Codes made by the earlier library (java-totp 1.7.1) for secrets made the earlier way, before design review 05
     * replaced it: the same secrets keep the same codes, so no administrator has to set OTP up again.
     */
    @Test
    void secretsSetUpBeforeKeepTheirCodes() {
        EARLIER_CODES.forEach(row -> assertThat(totp.code(row[0], Long.parseLong(row[1]))).as(row[0] + "@" + row[1])
                .isEqualTo(row[2]));
    }

    @Test
    void recoveryCodesIgnoreCaseSpacesAndDashes() {
        var codes = RecoveryCodes.generate();
        assertThat(codes).hasSize(RecoveryCodes.COUNT).doesNotHaveDuplicates();
        var shown = RecoveryCodes.format(codes.getFirst());
        assertThat(shown).matches("[A-Z2-9]{5}-[A-Z2-9]{5}");
        assertThat(RecoveryCodes.normalize(" " + shown.toLowerCase() + " ")).hasValue(codes.getFirst());
        assertThat(RecoveryCodes.normalize("123456")).isEmpty();
        assertThat(RecoveryCodes.normalize("ABCDE-FGHI0")).isEmpty();
    }

    @Test
    void theQrCodeIsAPngDataImageOfTheSetupAddress() throws Exception {
        var secret = totp.newSecret();
        assertThat(secret).matches("[A-Z2-7]{32}");
        var address = totp.setupAddress("Javaboard", "otp-admin", secret);
        assertThat(address).startsWith("otpauth://totp/").contains("otp-admin", "secret=" + secret, "issuer=Javaboard",
                "digits=6", "period=30").containsIgnoringCase("algorithm=SHA1");

        var image = totp.qrImage("Javaboard", "otp-admin", secret);
        assertThat(image).startsWith("data:image/png;base64,");
        var png = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(image.substring(image.indexOf(',') + 1))));
        assertThat(png.getWidth()).isEqualTo(TotpCodes.QR_SIZE);
        int[] pixels = png.getRGB(0, 0, png.getWidth(), png.getHeight(), null, 0, png.getWidth());
        var read = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(
                new RGBLuminanceSource(png.getWidth(), png.getHeight(), pixels))));
        assertThat(read.getText()).isEqualTo(address);
    }

    /** Secret, step, code. */
    private static final java.util.List<String[]> EARLIER_CODES = java.util.List.of(
            new String[]{"MWBMQKOM56F7SXTU7V2SIAB6R4I3LGRX", "1", "868583"},
            new String[]{"MWBMQKOM56F7SXTU7V2SIAB6R4I3LGRX", "37037036", "425912"},
            new String[]{"MWBMQKOM56F7SXTU7V2SIAB6R4I3LGRX", "56666666", "199179"},
            new String[]{"MWBMQKOM56F7SXTU7V2SIAB6R4I3LGRX", "59000000", "341670"},
            new String[]{"MWBMQKOM56F7SXTU7V2SIAB6R4I3LGRX", "66666666", "524070"},
            new String[]{"MWBMQKOM56F7SXTU7V2SIAB6R4I3LGRX", "666666666", "437406"},
            new String[]{"AZVSG6AAWIK374DZXGZTQ6R2MYBUPXXW", "1", "587110"},
            new String[]{"AZVSG6AAWIK374DZXGZTQ6R2MYBUPXXW", "37037036", "032456"},
            new String[]{"AZVSG6AAWIK374DZXGZTQ6R2MYBUPXXW", "56666666", "935998"},
            new String[]{"AZVSG6AAWIK374DZXGZTQ6R2MYBUPXXW", "59000000", "855875"},
            new String[]{"AZVSG6AAWIK374DZXGZTQ6R2MYBUPXXW", "66666666", "028837"},
            new String[]{"AZVSG6AAWIK374DZXGZTQ6R2MYBUPXXW", "666666666", "217332"}
    );
}
