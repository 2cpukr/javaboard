package com.javaboard.controller.collection;

/**
 * Where the screen of the site's 모음 is.
 *
 * @param path       its address
 * @param view       its template
 * @param findsApart looking for posts is a tab of its own, not beside the posts already in it
 */
public record SiteCollectionDeskPlace(String path, String view, boolean findsApart) {

    String find() {
        return findsApart ? path + "/find" : path;
    }
}
