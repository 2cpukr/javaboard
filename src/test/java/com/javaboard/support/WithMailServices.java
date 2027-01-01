package com.javaboard.support;

import org.springframework.test.context.TestPropertySource;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** {@link WithRecordedMail} on a server with made-up keys of Resend and Brevo; test classes with it share one context. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@WithRecordedMail
@TestPropertySource(properties = {"javaboard.mail.resend.api-key=fake-resend-key", "javaboard.mail.brevo.smtp-login=fake-login",
        "javaboard.mail.brevo.smtp-key=fake-brevo-key", "javaboard.mail.brevo.webhook-token=" + WithMailServices.BREVO_TOKEN,
        "javaboard.mail.resend.webhook-secret=" + WithMailServices.RESEND_SECRET})
public @interface WithMailServices {

    String BREVO_TOKEN = "fake-brevo-webhook-token";
    /** "fake-resend-webhook-secret" in Base64. */
    String RESEND_SECRET = "whsec_ZmFrZS1yZXNlbmQtd2ViaG9vay1zZWNyZXQ=";
}
