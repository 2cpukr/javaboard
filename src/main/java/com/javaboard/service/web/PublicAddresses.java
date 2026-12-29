package com.javaboard.service.web;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.security.Security;
import java.util.Arrays;
import java.util.Locale;

/**
 * Whether the server may call an address someone else gave it (SSRF): a host name, not an IP literal, and every address
 * it resolves to on the public internet. The connection that follows goes to the addresses just checked: Java keeps a
 * looked-up name for a while (30 seconds by default), so the host cannot answer the check with one address and the
 * connection with another; with that keeping switched off ({@code networkaddress.cache.ttl=0}) nothing may be called.
 * Redirects are the caller's: check each one anew.
 */
public final class PublicAddresses {

    private PublicAddresses() {
    }

    /** Whether the address names a host on the internet by its look (no lookup): not an IP literal or a bare name. */
    public static boolean namesHost(URI address) {
        var host = address.getHost();
        return host != null && address.getRawUserInfo() == null && !host.startsWith("[") && !host.matches("[0-9.]+")
                && host.contains(".") && !host.toLowerCase(Locale.ROOT).endsWith(".localhost");
    }

    /** Whether the host may be called now: all its addresses are public and Java keeps them for the connection. */
    public static boolean callable(String host) throws UnknownHostException {
        return keepsChecked() && Arrays.stream(InetAddress.getAllByName(host)).allMatch(PublicAddresses::isPublic);
    }

    /** Whether an address is on the public internet (not this computer, a private network or a special range). */
    public static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        var bytes = address.getAddress();
        if (address instanceof Inet4Address) {
            int first = bytes[0] & 0xff;
            int second = bytes[1] & 0xff;
            return first != 0 && first < 224 && !(first == 100 && second >= 64 && second < 128) // 100.64/10 shared
                    && !(first == 192 && second == 0 && (bytes[2] & 0xff) == 0) // 192.0.0/24 protocol assignments
                    && !(first == 198 && (second == 18 || second == 19)); // 198.18/15 benchmarking
        }
        return (bytes[0] & 0xfe) != 0xfc; // fc00::/7 unique local
    }

    /** Whether Java keeps looked-up addresses, so the connection uses the ones checked. */
    public static boolean keepsChecked() {
        return !"0".equals(strip(Security.getProperty("networkaddress.cache.ttl")))
                && !"0".equals(strip(System.getProperty("sun.net.inetaddr.ttl")));
    }

    private static String strip(String value) {
        return value == null ? null : value.strip();
    }
}
