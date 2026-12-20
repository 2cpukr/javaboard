package com.javaboard.security.otp;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OtpSecretCipherTest {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void aSecretDecryptsOnlyForItsOwnUserAndNeverShowsInTheStoredValue() {
        var cipher = new OtpSecretCipher(KEY);
        var stored = cipher.encrypt(7, "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP");

        assertThat(stored).startsWith(OtpSecretCipher.VERSION).doesNotContain("JBSWY3DP").hasSizeLessThan(255);
        assertThat(cipher.encrypt(7, "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP")).isNotEqualTo(stored);
        assertThat(cipher.decrypt(7, stored)).isEqualTo("JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP");
        // Copied onto another account, or read with another key, it does not decrypt.
        assertThatThrownBy(() -> cipher.decrypt(8, stored)).isInstanceOf(IllegalStateException.class);
        var otherKey = new OtpSecretCipher(Base64.getEncoder().encodeToString("x".repeat(32).getBytes()));
        assertThatThrownBy(() -> otherKey.decrypt(7, stored)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void withoutAKeyOtpIsUnavailableAndAMalformedKeyStopsStartup() {
        var none = new OtpSecretCipher("");
        assertThat(none.available()).isFalse();
        assertThatThrownBy(() -> none.encrypt(1, "A")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new OtpSecretCipher("not base64!")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JAVABOARD_OTP_ENCRYPTION_KEY");
        assertThatThrownBy(() -> new OtpSecretCipher(Base64.getEncoder().encodeToString(new byte[16])))
                .isInstanceOf(IllegalStateException.class);
    }
}
