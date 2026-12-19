package com.javaboard.service.footer;

/**
 * One link in the site footer; {@code emphasized} shows it in bold (the privacy policy), {@code newRow} starts a new
 * row of links before it (an empty line in {@code footer.links}). Smaller {@code order} first.
 */
public record FooterLink(String title, String href, boolean emphasized, int order, boolean newRow) {

    public FooterLink(String title, String href, boolean emphasized, int order) {
        this(title, href, emphasized, order, false);
    }
}
