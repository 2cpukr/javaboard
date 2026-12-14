package com.javaboard.service.footer;

/** One link in the site footer; {@code emphasized} shows it in bold (the privacy policy). Smaller {@code order} first. */
public record FooterLink(String title, String href, boolean emphasized, int order) {
}
