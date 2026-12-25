package com.javaboard.initializer.admin;

import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * The terminal for {@link FirstAdminCommand}: a line is read as typed, a secret without showing it. Without a terminal
 * (input piped in, or bootRun, where Gradle stands between) both are plain lines from standard input. Tests replace this
 * bean.
 */
@Component
public class AdminPrompt {

    private final Console console = System.console();
    private BufferedReader input;

    public void say(String message) {
        System.out.println(message);
    }

    /** The next line; {@link EndOfInput} when there is none. */
    public String line(String label) {
        if (console != null) {
            return orEnd(console.readLine("%s", label));
        }
        // A line of its own: Gradle draws its progress over an unfinished one.
        System.out.println(label.strip());
        try {
            return orEnd(reader().readLine());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A line typed without showing it; {@link EndOfInput} when there is none. */
    public String secret(String label) {
        if (console != null) {
            char[] typed = console.readPassword("%s", label);
            return orEnd(typed == null ? null : new String(typed));
        }
        return line(label);
    }

    private static String orEnd(String value) {
        if (value == null) {
            throw new EndOfInput();
        }
        return value;
    }

    /** The input ended (Ctrl+D, or the piped input ran out) before the answers were all given. */
    public static class EndOfInput extends RuntimeException {
        public EndOfInput() {
            super(null, null, false, false);
        }
    }

    private BufferedReader reader() {
        if (input == null) {
            input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        }
        return input;
    }
}
