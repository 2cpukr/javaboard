package com.javaboard.service.block;

import java.util.List;
import java.util.Optional;

/** The IP addresses one record screen shows masked, for blocking one by its row ({@link RecordedAddressBlocks}). */
public interface RecordedAddress {

    /** The screen's admin menu; whoever blocks by its rows may see it. */
    String menu();

    /** The address of row {@code id}, empty when there is none. */
    Optional<String> address(long id);

    /** What the note of a block made from row {@code id} says. */
    String reason(long id);

    /** Every note {@link #reason} gives: no administrator wrote them ({@link IpBlockReasons}). */
    List<String> reasons();
}
