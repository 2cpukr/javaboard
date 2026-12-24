package com.javaboard.controller.collection;

/**
 * Where a site collection's screen is.
 *
 * @param path       its address, without the collection's id
 * @param view       its template
 * @param findsApart looking for posts is a tab of its own, not beside the posts already in it
 */
public record SiteCollectionDeskPlace(String path, String view, boolean findsApart) {

    String base(Long id) {
        return path + "/" + id;
    }

    String find(Long id) {
        return findsApart ? base(id) + "/find" : base(id);
    }
}
