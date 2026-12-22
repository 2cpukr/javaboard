package com.javaboard.security.admin;

import com.javaboard.security.AdminArea;
import com.javaboard.service.block.IpRange;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Who may reach the admin area ({@code /admin/**}, {@code /api/admin/**}), read once at startup from server settings
 * (environment variables), never from the database, so nobody can shut the administrators out from a screen.
 * <ul>
 *   <li>{@code JAVABOARD_ADMIN_PATH}: a secret first path segment. The admin area then answers only at
 *   {@code /<path>/admin/**} and {@code /<path>/api/admin/**}; the plain addresses give 404 ({@link AdminGateFilter}).</li>
 *   <li>{@code JAVABOARD_ADMIN_ALLOWED_IPS}: IPv4 addresses and ranges, comma separated. Any other client gets 404 there.</li>
 * </ul>
 * A wrong value stops the server at startup instead of silently opening the admin area.
 */
@Component
public class AdminAccess {

    static final String BAD_PATH = "JAVABOARD_ADMIN_PATH는 영문·숫자·-·_로 된 8~64자여야 합니다(예: 무작위 문자열).";
    static final String BAD_ADDRESS = "JAVABOARD_ADMIN_ALLOWED_IPS의 값이 올바르지 않습니다: ";
    private static final Pattern PATH = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    private final String prefix;
    private final List<IpRange> allowed;

    public AdminAccess(@Value("${javaboard.security.admin.path:}") String path,
                       @Value("${javaboard.security.admin.allowed-ips:}") String allowedIps) {
        var segment = path == null ? "" : path.strip();
        if (segment.startsWith("/")) {
            segment = segment.substring(1);
        }
        if (!segment.isEmpty() && (!PATH.matcher(segment).matches() || segment.equalsIgnoreCase("admin")
                || segment.equalsIgnoreCase("api"))) {
            throw new IllegalStateException(BAD_PATH);
        }
        this.prefix = segment.isEmpty() ? "" : "/" + segment;
        this.allowed = Arrays.stream(allowedIps == null ? new String[0] : allowedIps.split(","))
                .map(String::strip)
                .filter(text -> !text.isEmpty())
                .map(text -> IpRange.parse(text).orElseThrow(() -> new IllegalStateException(BAD_ADDRESS + text)))
                .toList();
    }

    /** {@code /<secret>} in front of the admin addresses, or empty when they stay at {@code /admin}. */
    public String prefix() {
        return prefix;
    }

    /** Whether a client address may reach the admin area: any address when no list is set. */
    public boolean allows(String clientAddress) {
        return allowed.isEmpty() || allowed.stream().anyMatch(range -> range.contains(clientAddress));
    }

    /**
     * The address with the secret path, when it is an admin address of this site ({@code /admin...} after the context
     * path, or {@code http(s)://this-host/admin...}); anything else, and every address without a secret path, unchanged.
     */
    public String secret(String url, String context, String serverName) {
        return secret(url, context, serverName, AdminArea::contains);
    }

    /** {@link #secret(String, String, String)} for the addresses {@code area} calls admin ones (module doors too). */
    String secret(String url, String context, String serverName, java.util.function.Predicate<String> area) {
        if (url == null || prefix.isEmpty()) {
            return url;
        }
        int start = pathStart(url, serverName);
        if (start < 0 || !url.startsWith(context, start)) {
            return url;
        }
        int at = start + context.length();
        int end = url.length();
        for (char stop : new char[]{'?', '#'}) {
            int found = url.indexOf(stop, at);
            if (found >= 0 && found < end) {
                end = found;
            }
        }
        if (!area.test(url.substring(at, end))) {
            return url;
        }
        return url.substring(0, at) + prefix + url.substring(at);
    }

    /** Where the path begins: 0 for {@code /path}, after the host for {@code http(s)://this-host/path}, else -1. */
    private static int pathStart(String url, String serverName) {
        if (url.startsWith("/")) {
            return url.startsWith("//") ? -1 : 0;
        }
        int scheme = url.indexOf("://");
        if (scheme < 0 || !url.regionMatches(true, 0, "http", 0, 4)) {
            return -1;
        }
        int slash = url.indexOf('/', scheme + 3);
        var authority = url.substring(scheme + 3, slash < 0 ? url.length() : slash);
        var host = authority.contains(":") ? authority.substring(0, authority.indexOf(':')) : authority;
        return slash >= 0 && host.equalsIgnoreCase(serverName) ? slash : -1;
    }
}
