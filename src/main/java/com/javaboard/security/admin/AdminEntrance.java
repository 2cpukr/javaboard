package com.javaboard.security.admin;

/**
 * A second door to the admin area for a module of its own (a shop, for one), declared as a bean by the module.
 * {@code /<path>/...} serves the admin pages {@code /admin/...} with the same accounts, second sign-in step, permissions
 * and audit logs, but its sidebar shows only the menus whose keys start with {@link #menuPrefix()}, and those menus
 * open only there ({@code /admin/<prefix>...} sends a browser to {@code /<path>/<prefix>...}). With a secret admin path
 * the door is {@code /<secret>/<path>}. See {@link AdminEntrances}.
 */
public interface AdminEntrance {

    /** The first path segment, like {@code shop-admin}: letters, digits and {@code -}, not {@code admin} or {@code api}. */
    String path();

    /** The start of the menu keys of this door, like {@code shop-} (ends with {@code -}). */
    String menuPrefix();

    /** The name shown in the header and on the sign-in page, like {@code 쇼핑몰 관리}. */
    String label();
}
