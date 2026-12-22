package com.javaboard.config;

import org.springframework.context.aot.AbstractAotProcessor;
import org.springframework.util.ClassUtils;

import java.util.Map;

/**
 * Starts from the beans worked out while the jar was built (Spring AOT, {@code processAot} in build.gradle) instead of
 * looking for them at every start, when the jar carries them: {@code bootRun}, the tests and a site jar built without
 * them start the ordinary way. {@code -Dspring.aot.enabled=false} turns it off.
 * <p>
 * Conditions on beans ({@code @ConditionalOnProperty}, {@code @Profile}) are decided at the build, so a choice the
 * server's settings make belongs in a {@code @Bean} method or in the class itself ({@code PreparedStartTest}).
 */
public final class PreparedStart {

    static final String PROPERTY = "spring.aot.enabled";
    /** The generated class Spring looks for, named after the main class. */
    static final String BEANS = "com.javaboard.JavaboardApplication__ApplicationContextInitializer";

    private PreparedStart() {
    }

    /** Called from main before Spring starts. */
    public static void useIfPresent() {
        if (System.getProperty(PROPERTY) == null && ClassUtils.isPresent(BEANS, PreparedStart.class.getClassLoader())) {
            System.setProperty(PROPERTY, "true");
        }
    }

    /**
     * Settings for the start that only works out the beans (the build of the jar, also a site's), none otherwise. That
     * start has no database, and what a starting site reports about itself (the banner, Hibernate's "Database info" with
     * everything unknown) looked like an error in the build's output. Warnings and errors are still printed, except
     * that Hibernate finds the stand-in dialect Spring Data sets for this needless.
     */
    public static Map<String, Object> buildSettings() {
        if (!Boolean.getBoolean(AbstractAotProcessor.AOT_PROCESSING)) {
            return Map.of();
        }
        return Map.of("spring.main.banner-mode", "off",
                "logging.level.root", "WARN",
                "logging.level.org.hibernate.orm.deprecation", "ERROR");
    }
}
