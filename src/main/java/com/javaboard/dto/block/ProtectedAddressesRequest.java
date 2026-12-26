package com.javaboard.dto.block;

/** The addresses and ranges that must not be blocked, one per line. */
public record ProtectedAddressesRequest(String addresses) {
}
