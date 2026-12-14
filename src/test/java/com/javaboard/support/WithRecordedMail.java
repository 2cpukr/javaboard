package com.javaboard.support;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Mail set up in the environment (host, sender, site address) and sent at once into {@link RecordingMail}; test
 * classes with it share one context.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import(RecordingMail.class)
@TestPropertySource(properties = {"javaboard.mail.host=localhost", "javaboard.mail.from=Javaboard <no-reply@example.test>",
        "javaboard.site-url=https://board.example.test/", "javaboard.outbox.async=false", "javaboard.mail.cache-ttl=0s"})
public @interface WithRecordedMail {
}
