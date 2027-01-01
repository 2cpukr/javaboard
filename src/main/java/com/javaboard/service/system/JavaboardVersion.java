package com.javaboard.service.system;

import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * The javaboard version that is running ({@code version} in build.gradle, written into the jar when it is built). For
 * administrators only: visitors and the public APIs are not told which version a site runs.
 */
public final class JavaboardVersion {

    private static final String CURRENT = read();

    private JavaboardVersion() {
    }

    /** For example "0.7.98-beta". */
    static String current() {
        return CURRENT;
    }

    /** The number alone, for example "0.7.98", beside the logo of every admin screen. */
    public static String number() {
        return CURRENT.split("-", 2)[0];
    }

    private static String read() {
        try {
            return new ClassPathResource("com/javaboard/version.txt").getContentAsString(StandardCharsets.UTF_8).strip();
        } catch (IOException missing) {
            throw new UncheckedIOException(missing);
        }
    }
}
