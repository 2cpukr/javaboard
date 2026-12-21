package com.javaboard.support;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a browser test class (opt-in: runs only with {@code JAVABOARD_BROWSER_TESTS=true}). Put it on every concrete
 * class: JUnit does not inherit these conditions from {@link BrowserTestSupport}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Tag("browser")
@EnabledIfEnvironmentVariable(named = "JAVABOARD_BROWSER_TESTS", matches = "true")
public @interface BrowserTest {
}
