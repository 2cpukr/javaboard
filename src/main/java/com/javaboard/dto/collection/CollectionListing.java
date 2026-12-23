package com.javaboard.dto.collection;

import java.util.List;

/** The posts a viewer sees of a collection, and how many more their membership or level keeps from them. */
public record CollectionListing(List<CollectionTile> tiles, int hidden) {
}
