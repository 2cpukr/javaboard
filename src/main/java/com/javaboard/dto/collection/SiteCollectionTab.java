package com.javaboard.dto.collection;

/** A tab above the site's collections: the newest posts, one collection, or all of them. */
public record SiteCollectionTab(String title, String path, boolean current) {
}
