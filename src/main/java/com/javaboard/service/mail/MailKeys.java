package com.javaboard.service.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The secrets of the mail services, read from the server's environment only: never stored, shown or logged. Screens
 * are told whether there is one.
 */
@Component
public class MailKeys {

    private final String resendKey;
    private final String resendWebhook;
    private final String brevoLogin;
    private final String brevoKey;
    private final String brevoWebhook;
    private final String otherPassword;

    public MailKeys(@Value("${javaboard.mail.resend.api-key:}") String resendKey,
                    @Value("${javaboard.mail.resend.webhook-secret:}") String resendWebhook,
                    @Value("${javaboard.mail.brevo.smtp-login:}") String brevoLogin,
                    @Value("${javaboard.mail.brevo.smtp-key:}") String brevoKey,
                    @Value("${javaboard.mail.brevo.webhook-token:}") String brevoWebhook,
                    @Value("${javaboard.mail.password:}") String otherPassword) {
        this.resendKey = resendKey.strip();
        this.resendWebhook = resendWebhook.strip();
        this.brevoLogin = brevoLogin.strip();
        this.brevoKey = brevoKey.strip();
        this.brevoWebhook = brevoWebhook.strip();
        this.otherPassword = otherPassword;
    }

    /** Whether the server has what signs in to the service. */
    public boolean sends(MailProvider provider) {
        return !password(provider).isEmpty() && (provider != MailProvider.BREVO || !brevoLogin.isEmpty());
    }

    /** Whether the server has what tells that a bounce really comes from the service. */
    public boolean hearsBounces(MailProvider provider) {
        return !webhookSecret(provider).isEmpty();
    }

    /** The SMTP account of a {@link MailProvider#service() service}. */
    String login(MailProvider provider) {
        return provider == MailProvider.BREVO ? brevoLogin : "resend";
    }

    String password(MailProvider provider) {
        return switch (provider) {
            case RESEND -> resendKey;
            case BREVO -> brevoKey;
            case OTHER -> otherPassword;
        };
    }

    /** What the service's reports are checked with, "" when the server has none. */
    public String webhookSecret(MailProvider provider) {
        return switch (provider) {
            case RESEND -> resendWebhook;
            case BREVO -> brevoWebhook;
            case OTHER -> "";
        };
    }
}
