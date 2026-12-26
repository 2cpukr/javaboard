package com.javaboard.service.block;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * An IPv4 address range written as {@code a.b.c.d/prefix}: {@code /32} is one address, {@code /24} the 256 addresses
 * sharing the first three numbers. The address given is reduced to the range's first address
 * ({@code 192.168.1.1/24} is {@code 192.168.1.0/24}); without a prefix it means {@code /32}.
 */
public record IpRange(int network, int prefix) {

    /** Narrowest and widest ranges administrators may block; /8 is already 16 million addresses. */
    public static final int MIN_PREFIX = 8;
    public static final int MAX_PREFIX = 32;
    public static final String INVALID = "IP 주소를 192.168.1.1 또는 192.168.1.0/24처럼 입력하세요(IPv4, 대역은 /8~/32).";

    private static final Pattern FORMAT = Pattern.compile("(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})(?:\\s*/\\s*(\\d{1,2}))?");
    private static final String MAPPED_PREFIX = "::ffff:";

    public IpRange {
        if (prefix < MIN_PREFIX || prefix > MAX_PREFIX) {
            throw new IllegalArgumentException(INVALID);
        }
        network = network & mask(prefix);
    }

    /** What an administrator typed ({@code 192.168.1.1}, {@code 192.168.1.1/24}, {@code 192.168.1.1 / 24}). */
    public static Optional<IpRange> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        var matcher = FORMAT.matcher(text.strip());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        int address = 0;
        for (int i = 1; i <= 4; i++) {
            int part = Integer.parseInt(matcher.group(i));
            if (part > 255) {
                return Optional.empty();
            }
            address = (address << 8) | part;
        }
        int prefix = matcher.group(5) == null ? MAX_PREFIX : Integer.parseInt(matcher.group(5));
        if (prefix < MIN_PREFIX || prefix > MAX_PREFIX) {
            return Optional.empty();
        }
        return Optional.of(new IpRange(address, prefix));
    }

    /** A client address as the server sees it; empty for anything that is not IPv4 (IPv4-mapped IPv6 counts). */
    public static Optional<Integer> address(String clientAddress) {
        if (clientAddress == null) {
            return Optional.empty();
        }
        var text = clientAddress.regionMatches(true, 0, MAPPED_PREFIX, 0, MAPPED_PREFIX.length())
                ? clientAddress.substring(MAPPED_PREFIX.length()) : clientAddress;
        return parse(text).filter(range -> range.prefix() == MAX_PREFIX && !text.contains("/")).map(IpRange::network);
    }

    public boolean contains(int address) {
        return (address & mask(prefix)) == network;
    }

    public boolean contains(String clientAddress) {
        return address(clientAddress).map(this::contains).orElse(false);
    }

    /** Whether the two ranges have an address in common (one then lies within the other). */
    public boolean overlaps(IpRange other) {
        return contains(other.network) || other.contains(network);
    }

    /** How many addresses the range holds. */
    public long size() {
        return 1L << (MAX_PREFIX - prefix);
    }

    public String first() {
        return dotted(network);
    }

    public String last() {
        return dotted(network | ~mask(prefix));
    }

    /** The stored form, e.g. {@code 192.168.1.0/24}. */
    @Override
    public String toString() {
        return first() + "/" + prefix;
    }

    /** As administrators write it: one address without its {@code /32}. */
    public String text() {
        return prefix == MAX_PREFIX ? first() : toString();
    }

    private static int mask(int prefix) {
        return prefix == 0 ? 0 : -1 << (MAX_PREFIX - prefix);
    }

    private static String dotted(int address) {
        return (address >>> 24) + "." + ((address >>> 16) & 255) + "." + ((address >>> 8) & 255) + "." + (address & 255);
    }
}
