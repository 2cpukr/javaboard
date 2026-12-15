package com.javaboard.service.settings;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A setting that lists sites by host name, one per line ("example.com", which also covers its sub-domains), such as
 * the sites allowed to show this site's images or the AI apps members may connect.
 */
public final class HostList {

    public static final int MAX_HOSTS = 100;
    static final int MAX_LENGTH = 253;
    private static final Pattern HOST = Pattern.compile("^(?=.{1,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)*$");

    private HostList() {
    }

    /** The hosts of a typed list, lower case; empty when one is not a host name. */
    public static Optional<List<String>> parse(String value) {
        return SettingLines.parse(value, MAX_HOSTS, MAX_LENGTH, host -> host.toLowerCase(Locale.ROOT))
                .map(hosts -> hosts.stream().map(host -> host.toLowerCase(Locale.ROOT)).toList())
                .filter(hosts -> hosts.stream().allMatch(host -> HOST.matcher(host).matches()));
    }

    /** Whether {@code host} is one of the listed sites or under one. */
    public static boolean covers(List<String> hosts, String host) {
        if (host == null) {
            return false;
        }
        var lower = host.toLowerCase(Locale.ROOT);
        return hosts.stream().anyMatch(listed -> lower.equals(listed) || lower.endsWith("." + listed));
    }
}
