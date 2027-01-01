package com.javaboard.service.board.home;

import com.javaboard.domain.banner.BannerScreen;
import com.javaboard.dto.common.Codes;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * One line of the home columns ({@link HomeLayout}): {@code recent}, {@code recent2}, {@code popular}, {@code popular2},
 * {@code links} or a board code, with how many posts it shows when a number follows ({@code recent 20}; {@code posts} is 0 without one: the
 * usual number), or {@code banner:} and the code of a banner group, then {@code :pc} or {@code :phone} for one that has its
 * place there only ({@code screen}; {@code null}: on both).
 */
record HomeLine(String code, int posts, boolean banner, BannerScreen screen) {

    /** The most posts one place shows. */
    static final int MAX_POSTS = 30;

    private static final String BANNER = "banner:";
    private static final Pattern SCREEN = Pattern.compile("([^:\\s]+)(?:\\s*:\\s*(pc|phone))?", Pattern.CASE_INSENSITIVE);
    private static final Pattern POSTS = Pattern.compile("(\\S+)(?:\\s+(\\d{1,2}))?");

    HomeLine(String code, int posts) {
        this(code, posts, false, null);
    }

    /** The banner group on {@code screen}, or on both when that is {@code null}. */
    static HomeLine banner(String group, BannerScreen screen) {
        return new HomeLine(group, 0, true, screen);
    }

    boolean banner(String group) {
        return banner && code.equals(group);
    }

    /** Whether a page of this kind has the line. */
    boolean on(BannerScreen page) {
        return screen == null || screen == page;
    }

    /** The line where it is left once it is taken off {@code page} (off both when that is {@code null}). */
    Optional<HomeLine> off(BannerScreen page) {
        if (page == null || screen == page) {
            return Optional.empty();
        }
        return Optional.of(screen != null ? this : banner(code, page == BannerScreen.PC ? BannerScreen.PHONE : BannerScreen.PC));
    }

    /** The line's meaning; empty when it is not one of these. */
    static Optional<HomeLine> of(String line) {
        if (line.startsWith(BANNER)) {
            var parts = SCREEN.matcher(line.substring(BANNER.length()).strip());
            return !parts.matches() ? Optional.empty() : code(Codes.normalize(parts.group(1))).map(code -> banner(code,
                    parts.group(2) == null ? null : BannerScreen.valueOf(parts.group(2).toUpperCase(Locale.ROOT))));
        }
        var parts = POSTS.matcher(line);
        if (!parts.matches()) {
            return Optional.empty();
        }
        int posts = parts.group(2) == null ? 0 : Integer.parseInt(parts.group(2));
        if (posts > MAX_POSTS || parts.group(2) != null && posts == 0) {
            return Optional.empty();
        }
        return code(parts.group(1)).map(code -> new HomeLine(code, posts));
    }

    private static Optional<String> code(String code) {
        return Optional.ofNullable(code).filter(value -> SiteMenu.CODE.matcher(value).matches());
    }

    String text() {
        return banner ? BANNER + code + (screen == null ? "" : ":" + screen.name().toLowerCase(Locale.ROOT)) : posts == 0 ? code : code + " " + posts;
    }
}
