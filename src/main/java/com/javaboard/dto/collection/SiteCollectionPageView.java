package com.javaboard.dto.collection;

import java.util.List;
import java.util.Map;

/**
 * A site collection as one viewer sees it.
 *
 * @param picker  who picked the posts, {@code null} for nobody to name
 * @param bylines whose each post is, by post id
 * @param hidden  how many more the viewer's membership or level keeps from them
 */
public record SiteCollectionPageView(CollectionLook look, String intro, String picker, List<CollectionTile> tiles,
                                     Map<Long, SiteCollectionByline> bylines, int hidden) {

    public boolean empty() {
        return tiles.isEmpty() && hidden == 0;
    }

    /** The first three pictures, for the page of every collection. */
    public List<String> pictures() {
        return tiles.stream().map(CollectionTile::imageUrl).filter(url -> url != null).limit(3).toList();
    }
}
