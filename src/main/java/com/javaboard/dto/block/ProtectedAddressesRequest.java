package com.javaboard.dto.block;

/** The addresses and ranges that must not be blocked, one per line, each with its reason after a {@code #}. */
public record ProtectedAddressesRequest(String addresses) {
}
