package com.javaboard.dto.collection;

import com.javaboard.domain.collection.CollectionStyle;

/**
 * The "제목과 스타일" box of a site collection, saved at once.
 *
 * @param theme one of the site's themes, blank to follow the site's, {@value #IMPORTED} to keep the imported colours in use
 */
public record SiteCollectionDressForm(SiteCollectionNameForm name, CollectionStyle style, String theme) {

    public static final String IMPORTED = "imported";
}
