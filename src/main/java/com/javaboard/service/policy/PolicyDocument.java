package com.javaboard.service.policy;

/**
 * A site policy shown to everyone: its id in URLs ({@code /policies/<id>}, {@code /api/admin/policies/<id>}; also the
 * {@code user_consents.consent_type} of a member's agreement), its title, the {@code site_settings} key holding its
 * text, how it is agreed to, and the text a new site starts with (empty for most: see {@code docs/policies}). The
 * footer links are the administrator's ({@code footer.links}, {@link com.javaboard.service.footer.FooterExtras}).
 */
public record PolicyDocument(String id, String title, String settingKey, PolicyConsent consent, String initialText) {

    public PolicyDocument(String id, String title, String settingKey, PolicyConsent consent) {
        this(id, title, settingKey, consent, "");
    }

    /** The site setting that switches an optional agreement on ({@code policy.<id>.enabled}). */
    public String enabledKey() {
        return settingKey + ".enabled";
    }

    public boolean optional() {
        return consent == PolicyConsent.OPTIONAL;
    }
}
