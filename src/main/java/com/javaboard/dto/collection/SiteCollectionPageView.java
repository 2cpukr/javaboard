package com.javaboard.dto.collection;

import com.javaboard.service.member.MemberDisplayNames;

import java.util.List;
import java.util.Map;

/**
 * The site's 모음 as one viewer sees it.
 *
 * @param bylines whose each post is, by post id
 */
public record SiteCollectionPageView(CollectionLook look, String intro, List<CollectionTile> tiles,
                                     Map<Long, MemberDisplayNames.Author> bylines) {
}
