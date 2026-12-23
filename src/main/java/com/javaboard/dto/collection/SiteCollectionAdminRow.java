package com.javaboard.dto.collection;

/** A site collection on the super administrators' list; {@code manager} is {@code null} for nobody. */
public record SiteCollectionAdminRow(Long id, String title, String manager, String managerUsername, long posts, boolean open,
                                     boolean firstPage, String path) {
}
