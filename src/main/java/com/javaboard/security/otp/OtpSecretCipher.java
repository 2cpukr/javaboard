package com.javaboard.security.otp;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Keeps OTP secrets apart from the database: they are stored encrypted (AES-256-GCM) with a key that exists only in
 * the environment ({@code JAVABOARD_OTP_ENCRYPTION_KEY}, 32 random bytes in Base64), so neither a copy of the database
 * nor the key alone gives the codes. Each secret is bound to its user id (associated data), so a stored value copied
 * onto another account does not decrypt. Without the key OTP cannot be set up or checked ({@link #available()}); a malformed key stops startup.
 */
@Component
public class OtpSecretCipher {

    static final String VERSION = "v1:";
    private static final int KEY_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec secretKey;
    private final SecureRandom random = new SecureRandom();

    public OtpSecretCipher(@Value("${javaboard.otp.encryption-key:}") String encodedKey) {
        if (encodedKey == null || encodedKey.isBlank()) {
            this.secretKey = null;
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
        this.secretKey = new SecretKeySpec(derive(master, "javaboard-otp-secret"), "AES");
    }

    private static String invalidKey() {
        return "JAVABOARD_OTP_ENCRYPTION_KEY must be " + KEY_BYTES + " random bytes in Base64 (openssl rand -base64 32)";
    }

    /** Whether the environment holds the key, so OTP can be set up and checked. */
    public boolean available() {
        return secretKey != null;
    }

    public String encrypt(long userId, String secret) {
        var iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        try {
            var cipher = cipher(Cipher.ENCRYPT_MODE, iv, userId);
            var sealed = cipher.doFinal(secret.getBytes(StandardCharsets.UTF_8));
            var out = ByteBuffer.allocate(iv.length + sealed.length).put(iv).put(sealed).array();
            return VERSION + Base64.getEncoder().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not encrypt the OTP secret", e);
        }
    }

    /** The secret, or an {@link IllegalStateException} when the value was not made by this key for this user. */
    public String decrypt(long userId, String stored) {
        if (stored == null || !stored.startsWith(VERSION)) {
            throw new IllegalStateException("Unknown OTP secret format");
        }
        try {
            var bytes = Base64.getDecoder().decode(stored.substring(VERSION.length()));
            var cipher = cipher(Cipher.DECRYPT_MODE, java.util.Arrays.copyOf(bytes, IV_BYTES), userId);
            return new String(cipher.doFinal(bytes, IV_BYTES, bytes.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("The OTP secret does not decrypt with this key", e);
        }
    }

    private Cipher cipher(int mode, byte[] iv, long userId) throws GeneralSecurityException {
        requireKey();
        var cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, secretKey, new GCMParameterSpec(TAG_BITS, iv));
        cipher.updateAAD(("user:" + userId).getBytes(StandardCharsets.UTF_8));
        return cipher;
    }

    private void requireKey() {
        if (!available()) {
            throw new IllegalStateException("JAVABOARD_OTP_ENCRYPTION_KEY is not set");
        }
    }

    private static byte[] derive(byte[] master, String purpose) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(master, "HmacSHA256"));
            return mac.doFinal(purpose.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not derive the OTP keys", e);
        }
    }
}
