package com.javaboard.service.common;

import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * The lines of names kept in text files: every {@code <folder>/*.txt} on the class path, the core's and a site's own.
 * Empty lines and {@code #} comments are left out; a line in brackets starts a part of the file.
 */
public final class NameFiles {

    private NameFiles() {
    }

    /** All files together, an empty part ({@code []}) after each so that a part never goes on in the next file. */
    public static String read(String folder) {
        var text = new StringBuilder();
        try {
            for (var file : new PathMatchingResourcePatternResolver().getResources("classpath*:" + folder + "/*.txt")) {
                text.append(file.getContentAsString(StandardCharsets.UTF_8)).append("\n[]\n");
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return text.toString();
    }

    public static List<String> lines(String text) {
        return text.lines().map(String::strip).filter(line -> !line.isEmpty() && !line.startsWith("#")).toList();
    }

    /** The part a line starts ({@code [name]}), or {@code null} for any other line. */
    public static String part(String line) {
        return line.startsWith("[") ? line.substring(1, line.length() - 1) : null;
    }
}
