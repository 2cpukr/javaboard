package com.javaboard.security;

/**
 * Pages everyone sees, visitors too: a member who signs out on one stays there ({@link MemberSignOut}). An address open to
 * visitors ({@link SitePublicPages}) does not say so: a board's address is open, but the board may be for members or the
 * post secret. So a feature whose pages are worth staying on answers for each of them; from a page no bean of this type
 * knows, signing out leads home.
 */
@FunctionalInterface
public interface PagesForEveryone {

    /** Whether a visitor who opens this address now sees the page; {@code path} has no context path and no query. */
    boolean shows(String path);
}
