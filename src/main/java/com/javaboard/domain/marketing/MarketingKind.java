package com.javaboard.domain.marketing;

/**
 * What a site mailing is (V99 {@code marketing_campaigns.kind}): marketing, sent only to the members who agreed and
 * chose its way, with the common footer and a 수신거부 button; or a notice (공지), sent to every ACTIVE member of its
 * audience whatever they chose, by notification or message only, without footer or 수신거부, and taken away from the
 * members once its period ends ({@code expires_at}).
 */
public enum MarketingKind {
    MARKETING("마케팅"),
    NOTICE("공지");

    private final String label;

    MarketingKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
