package com.javaboard.security.restriction;

import java.util.List;

/**
 * Addresses that take something from members or visitors also while the site is read-only
 * ({@code SiteRestrictions.readOnly}): everything else that is sent is refused, so a new feature is closed without
 * saying so. A bean of this type (a feature's or a site repository's, e.g. a payment provider's answer about an order
 * made before) adds its own to those of the account ({@link AccountOpenWhileReadOnly}).
 */
public interface OpenWhileReadOnly {

    /** Path patterns (Spring {@code PathPattern}, each starting with {@code /}) open for every method. */
    List<String> paths();
}
