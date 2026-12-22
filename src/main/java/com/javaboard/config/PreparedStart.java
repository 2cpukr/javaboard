package com.javaboard.config;

import org.springframework.util.ClassUtils;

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
}
