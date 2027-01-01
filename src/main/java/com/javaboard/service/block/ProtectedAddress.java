package com.javaboard.service.block;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * One line of {@link ProtectedAddresses}: an address or range and, after a {@code #}, why it must not be
 * blocked ({@code 115.71.3.0/24 # 사무실}; a space alone will do as well). The reason is a note for administrators and may be empty.
 */
public record ProtectedAddress(IpRange range, String reason) {

    public static final int MAX_REASON = 50;

    private static final String ADDRESS = "\\d{1,3}(?:\\.\\d{1,3}){3}";
    private static final Pattern LINE = Pattern.compile("(" + ADDRESS + "(?:\\s*/\\s*\\d{1,2})?)(?:(?:\\s+|(?=#))(.*))?");
    /** A reason that is really a prefix length or a second address: taken as a note it would leave those open to blocking. */
    private static final Pattern MISTYPED = Pattern.compile("/.*|.*" + ADDRESS + ".*");

    /** Empty when the line does not start with an address or range, or its reason is too long or holds an address. */
    static Optional<ProtectedAddress> parse(String line) {
        var matcher = LINE.matcher(line.strip());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        var reason = matcher.group(2) == null ? "" : matcher.group(2).replaceFirst("^#+\\s*", "");
        if (reason.length() > MAX_REASON || MISTYPED.matcher(reason).matches()) {
            return Optional.empty();
        }
        return IpRange.parse(matcher.group(1)).map(range -> new ProtectedAddress(range, reason));
    }

    /** The stored line. */
    public String line() {
        return reason.isEmpty() ? range.text() : range.text() + " # " + reason;
    }

    /** In a message: the address, with its reason in brackets. */
    public String label() {
        return reason.isEmpty() ? range.text() : range.text() + " (" + reason + ")";
    }
}
