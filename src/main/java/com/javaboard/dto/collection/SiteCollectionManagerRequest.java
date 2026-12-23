package com.javaboard.dto.collection;

/** Who looks after a site collection from now on: a username, or {@code null} for nobody. */
public record SiteCollectionManagerRequest(String manager) {
}
