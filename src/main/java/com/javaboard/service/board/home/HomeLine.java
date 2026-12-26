package com.javaboard.service.board.home;

import com.javaboard.dto.common.Codes;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * One line of the home columns ({@link HomeLayout}): {@code recent}, {@code popular} or a board code, with how many
 * posts it shows when a number follows ({@code recent 20}; {@code posts} is 0 without one: the usual number), or
 * {@code banner:} and the code of a banner group.
 */
record HomeLine(String code, int posts, boolean banner) {

    /** The most posts one place shows. */
    static final int MAX_POSTS = 30;

    private static final String BANNER = "banner:";
    private static final Pattern POSTS = Pattern.compile("(\\S+)(?:\\s+(\\d{1,2}))?");

    static HomeLine banner(String group) {
        return new HomeLine(group, 0, true);
    }

    /** The line's meaning; empty when it is not one of these. */
    static Optional<HomeLine> of(String line) {
        if (line.startsWith(BANNER)) {
            return code(Codes.normalize(line.substring(BANNER.length()))).map(code -> new HomeLine(code, 0, true));
        }
        var parts = POSTS.matcher(line);
        if (!parts.matches()) {
            return Optional.empty();
        }
        int posts = parts.group(2) == null ? 0 : Integer.parseInt(parts.group(2));
        if (posts > MAX_POSTS || parts.group(2) != null && posts == 0) {
            return Optional.empty();
        }
        return code(parts.group(1)).map(code -> new HomeLine(code, posts, false));
    }

    private static Optional<String> code(String code) {
        return Optional.ofNullable(code).filter(value -> SiteMenu.CODE.matcher(value).matches());
    }

    /** A setting's lines; one that is not understood (put there past the settings screen) is left out. */
    static List<HomeLine> all(String value) {
        return SiteMenu.lines(value).stream().map(HomeLine::of).flatMap(Optional::stream).toList();
    }

    /** The setting as stored, one line each; empty when a line is not understood. */
    static Optional<String> checked(String value) {
        var lines = all(value);
        return lines.size() != SiteMenu.lines(value).size() ? Optional.empty()
                : Optional.of(lines.stream().map(HomeLine::text).collect(Collectors.joining("\n")));
    }

    String text() {
        return banner ? BANNER + code : posts == 0 ? code : code + " " + posts;
    }
}
