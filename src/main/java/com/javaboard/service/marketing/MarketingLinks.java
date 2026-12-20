package com.javaboard.service.marketing;

import com.javaboard.domain.marketing.MarketingCampaign;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;

/**
 * The address of a mailing's own page for one member ({@code /marketing/<mailing>/<token>}, a notice
 * {@code /notice/<mailing>/<token>}), opened without signing in: the formatted body and, for marketing, a button that
 * refuses that way of receiving marketing. The token is the member id sealed with
 * the mailing's own random key (AES-GCM): it shows nothing about the member, cannot be made for another member or
 * mailing, and a changed token fails its check. Nothing else is needed on the server, and deleting the mailing ends its
 * links.
 */
public final class MarketingLinks {

    public static final String PREFIX = "/marketing/";
    public static final String NOTICE_PREFIX = com.javaboard.dto.message.MessageView.NOTICE_PAGE;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int IV = 12;
    private static final int TAG_BITS = 128;

    private MarketingLinks() {
    }

    /** A new mailing's key. */
    public static String newKey() {
        var key = new byte[32];
        RANDOM.nextBytes(key);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(key);
    }

    /** The page of {@code campaign} for member {@code userId}. */
    public static String page(MarketingCampaign campaign, long userId) {
        var iv = new byte[IV];
        RANDOM.nextBytes(iv);
        try {
            var cipher = cipher(Cipher.ENCRYPT_MODE, campaign, iv);
            var sealed = cipher.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(userId).array());
            var token = ByteBuffer.allocate(IV + sealed.length).put(iv).put(sealed).array();
            return prefix(campaign.isNotice()) + campaign.getId() + "/" + Base64.getUrlEncoder().withoutPadding().encodeToString(token);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Where the pages of a notice or of marketing are. */
    public static String prefix(boolean notice) {
        return notice ? NOTICE_PREFIX : PREFIX;
    }

    /** The member a token of {@code campaign} was made for; empty when it was not made with this mailing's key. */
    public static Optional<Long> member(MarketingCampaign campaign, String token) {
        try {
            var bytes = Base64.getUrlDecoder().decode(token);
            if (bytes.length != IV + Long.BYTES + TAG_BITS / 8) {
                return Optional.empty();
            }
            var cipher = cipher(Cipher.DECRYPT_MODE, campaign, java.util.Arrays.copyOf(bytes, IV));
            var plain = cipher.doFinal(bytes, IV, bytes.length - IV);
            return Optional.of(ByteBuffer.wrap(plain).getLong());
        } catch (IllegalArgumentException | GeneralSecurityException refused) {
            return Optional.empty();
        }
    }

    private static Cipher cipher(int mode, MarketingCampaign campaign, byte[] iv) throws GeneralSecurityException {
        var cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(Base64.getUrlDecoder().decode(campaign.getUnsubscribeKey()), "AES"),
                new GCMParameterSpec(TAG_BITS, iv));
        // The way and the mailing are part of what is checked, so a token works for this mailing only.
        cipher.updateAAD((campaign.getId() + ":" + campaign.getChannel().name()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return cipher;
    }
}
