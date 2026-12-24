package com.javaboard.service.block;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Looking for an IP address on a screen that shows addresses masked ({@code 203.0.113.*}): the whole address, or whole
 * leading numbers, which the screen shows anyway. Any other part would let an address be found out figure by figure.
 */
public final class AddressSearch {

    /** One to three whole leading numbers of an IPv4 address. */
    private static final Pattern START = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){0,2}\\.?");

    private AddressSearch() {
    }

    public static boolean isWhole(String word) {
        return IpRange.address(word).isPresent();
    }

    /** The {@code LIKE} pattern of the addresses that start with the word's numbers; empty when it is no such start. */
    public static Optional<String> startPattern(String word) {
        return START.matcher(word).matches() ? Optional.of(word.endsWith(".") ? word + "%" : word + ".%") : Optional.empty();
    }
}
