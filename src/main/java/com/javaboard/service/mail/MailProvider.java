package com.javaboard.service.mail;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The ways the site's mails go out, chosen on 메일 설정 ({@link MailRoutes}): two services whose servers are known, so
 * only their keys are needed ({@link MailKeys}), and any other SMTP server ({@link MailSettings}).
 */
public enum MailProvider {

    /** Free plan: 100 mails a day. */
    RESEND("resend", "Resend", "smtp.resend.com", 100),
    /** Free plan: 300 mails a day; mails over it are not refused but kept until later, so the site must count itself. */
    BREVO("brevo", "Brevo", "smtp-relay.brevo.com", 300),
    OTHER("smtp", "다른 메일 서버", null, 0);

    private final String id;
    private final String label;
    private final String host;
    private final int dailyLimit;

    MailProvider(String id, String label, String host, int dailyLimit) {
        this.id = id;
        this.label = label;
        this.host = host;
        this.dailyLimit = dailyLimit;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    /** Its SMTP server; null for {@link #OTHER}, whose address is saved on the screen. */
    String host() {
        return host;
    }

    /** What its daily limit starts with. */
    int dailyLimit() {
        return dailyLimit;
    }

    /** A service the site has keys for, counts the mails of and hears bounces from. */
    public boolean service() {
        return host != null;
    }

    public static List<MailProvider> services() {
        return Arrays.stream(values()).filter(MailProvider::service).toList();
    }

    public static Optional<MailProvider> of(String id) {
        return Arrays.stream(values()).filter(provider -> provider.id.equals(id)).findFirst();
    }
}
