package com.javaboard.support;

import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Mail set up (host, sender, site address saved as the 메일 설정 screen would, {@link RecordingMail#TEST_SERVER}) and
 * sent at once into {@link RecordingMail}; test classes with it share one context.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import(RecordingMail.class)
@TestPropertySource(properties = {"javaboard.outbox.async=false", "javaboard.mail.cache-ttl=0s"})
public @interface WithRecordedMail {
}
