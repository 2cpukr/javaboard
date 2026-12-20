package com.javaboard.controller.admin;

import java.util.Arrays;
import java.util.List;

/**
 * The admin sidebar's "도움말" links, from {@code javaboard.admin.help-links}: "이름|주소" entries separated by commas.
 * Only http(s) addresses are kept, so a typo cannot turn into a script link; an entry without both parts is skipped.
 */
public final class AdminHelpLinks {

    public record Link(String name, String url) {
    }

    private AdminHelpLinks() {
    }

    public static List<Link> parse(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(","))
                .map(entry -> entry.split("\\|", 2))
                .filter(parts -> parts.length == 2)
                .map(parts -> new Link(parts[0].strip(), parts[1].strip()))
                .filter(link -> !link.name().isEmpty()
                        && (link.url().startsWith("https://") || link.url().startsWith("http://")))
                .toList();
    }
}
