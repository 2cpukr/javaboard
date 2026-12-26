package com.javaboard.service.visitor;

import java.util.List;
import java.util.Optional;

/**
 * User-Agents of systems and browsers hardly anybody reads the web with any more (Windows 95, Internet Explorer), so such a
 * name is most likely one a program made up.
 */
public final class OldBrowser {

    /** What the User-Agents contain, the system before the browser: the one found first is what to block. */
    private static final List<String> SIGNS = List.of("Windows 95", "Windows 98", "Win98", "Win95", "Win 9x", "Windows CE",
            "Windows NT 4", "Windows NT 5", "Windows NT 6.0", "Mac_PowerPC", "MSIE ");

    private OldBrowser() {
    }

    /** All of them, for looking User-Agents up. */
    public static List<String> signs() {
        return SIGNS;
    }

    /** The part of the User-Agent that tells it is old; empty for one of today. */
    public static Optional<String> sign(String userAgent) {
        return SIGNS.stream().filter(userAgent::contains).findFirst().map(String::strip);
    }
}
