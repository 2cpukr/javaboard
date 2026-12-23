package com.javaboard.service.board.share;

import java.util.List;

/**
 * What a post page shares and shows to link previews (Open Graph): its absolute address, title, a short description
 * and a picture, the share buttons and their targets' own scripts ({@code scripts}). A secret post, or one visitors may not read, shares only a generic title and no description.
 */
public record ShareView(String url, String title, String description, String image, String siteName,
                        List<Button> buttons, List<String> scripts) {

    /** The same without the description, for a viewer who blocked the author (the page covers the text). */
    public ShareView withoutDescription() {
        return new ShareView(url, title, "", image, siteName, buttons, scripts);
    }

    /** The same for another page that shows the post: its buttons share that page's address. */
    public ShareView at(String url) {
        return new ShareView(url, title, description, image, siteName, buttons, scripts);
    }

    /** One share button; {@code icon} is a fragment expression, or null for a text button (ShareTarget#icon). */
    public record Button(String key, String label, String icon) {
    }
}
