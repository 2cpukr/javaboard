package com.javaboard.security.otp;

import com.javaboard.security.SecretBox;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Base64;

/**
 * Keeps OTP secrets apart from the database: they are stored encrypted (AES-256-GCM) with a key that exists only in
 * the environment ({@code JAVABOARD_OTP_ENCRYPTION_KEY}, 32 random bytes in Base64), so neither a copy of the database
 * nor the key alone gives the codes. Each secret is bound to its user id (associated data), so a stored value copied
 * onto another account does not decrypt. Without the key OTP cannot be set up or checked ({@link #available()}); a malformed key stops startup.
 */
@Component
public class OtpSecretCipher {

    static final String VERSION = SecretBox.VERSION;
    private static final int KEY_BYTES = 32;

    private final SecretBox box;

    public OtpSecretCipher(@Value("${javaboard.otp.encryption-key:}") String encodedKey) {
        if (encodedKey == null || encodedKey.isBlank()) {
            this.box = null;
            return;
        }
        byte[] master;
        try {
            master = Base64.getDecoder().decode(encodedKey.strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(invalidKey(), e);
        }
        if (master.length != KEY_BYTES) {
            throw new IllegalStateException(invalidKey());
        }
        this.box = new SecretBox(master, "javaboard-otp-secret");
    }

    private static String invalidKey() {
        return "JAVABOARD_OTP_ENCRYPTION_KEY must be " + KEY_BYTES + " random bytes in Base64 (openssl rand -base64 32)";
    }

    /** Whether the environment holds the key, so OTP can be set up and checked. */
    public boolean available() {
        return box != null;
    }

    public String encrypt(long userId, String secret) {
        requireKey();
        return box.seal(owner(userId), secret);
    }

    /** The secret, or an {@link IllegalStateException} when the value was not made by this key for this user. */
    public String decrypt(long userId, String stored) {
        requireKey();
        return box.open(owner(userId), stored);
    }

    private static String owner(long userId) {
        return "user:" + userId;
    }

    private void requireKey() {
        if (!available()) {
            throw new IllegalStateException("JAVABOARD_OTP_ENCRYPTION_KEY is not set");
        }
    }
}
