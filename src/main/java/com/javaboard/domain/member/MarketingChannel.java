package com.javaboard.domain.member;

import java.util.Arrays;
import java.util.Optional;

/**
 * How a member who agreed to marketing information (마케팅 정보 수신 동의) wants to receive it, chosen on their page.
 * Each choice is a {@code user_consents} row of its own ({@link #consentType()}, e.g. {@code marketing.email}), so a
 * choice keeps when it was agreed to like the consent itself. javaboard takes no phone numbers, so SMS goes only to
 * members whose number a site has some other way (user's decision: choosing SMS does not ask for a number).
 */
public enum MarketingChannel {
    EMAIL("email", "이메일"),
    SMS("sms", "SMS"),
    NOTIFICATION("notification", "알림"),
    MESSAGE("message", "쪽지");

    /** The document the channels belong to ({@code PolicyDocuments}). */
    public static final String MARKETING = "marketing";

    private final String id;
    private final String label;

    MarketingChannel(String id, String label) {
        this.id = id;
        this.label = label;
    }

    public String id() { return id; }
    public String label() { return label; }

    /** The {@code user_consents.consent_type} of this choice. */
    public String consentType() {
        return MARKETING + "." + id;
    }

    public static Optional<MarketingChannel> of(String id) {
        return Arrays.stream(values()).filter(channel -> channel.id.equals(id)).findFirst();
    }
}
