package com.javaboard.dto.collection;

/** A collection's logo or banner as shown: its address and size in pixels. */
public record CollectionPicture(Long id, String url, int width, int height) {
}
