package com.javaboard.dto.collection;

import com.javaboard.domain.collection.PostCollection;

import java.util.List;

/**
 * The "모음 주소" box of the member's page.
 *
 * @param base   what stands before the chosen part ({@code https://example.com/collections/})
 * @param chosen the address the member chose, empty while it is the random one
 * @param old    addresses that still lead here
 */
public record CollectionAddressBox(String base, String chosen, PostCollection.AddressChange change, List<String> old) {
}
