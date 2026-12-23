package com.javaboard.dto.collection;

import com.javaboard.domain.collection.CollectionStyle;

/**
 * How a collection's pages look.
 *
 * @param path    its address
 * @param title   "<닉네임>의 글 모음", or the title of a site collection
 * @param theme   the site theme's id ({@code data-theme})
 * @param palette an imported theme's colours, {@code null} for none ({@code CollectionPalette.code})
 * @param owner   the viewer is its member (may change it, for a site collection)
 * @param ownerKey its member's public id, {@code null} for a site collection
 * @param open    open to others (its member sees a closed one too)
 */
public record CollectionLook(String path, String title, CollectionStyle style, String theme, String palette,
                             CollectionPicture logo, CollectionPicture banner, boolean owner, boolean open, String ownerKey) {

    /** The same in other colours, for its member's preview of an imported theme. */
    public CollectionLook withPalette(String theme, String palette) {
        return new CollectionLook(path, title, style, theme, palette, logo, banner, owner, open, ownerKey);
    }
}
