package com.javaboard.service.collection;

import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollectionItem;
import com.javaboard.dto.collection.CollectionMove;
import com.javaboard.service.collection.CollectionPosts.Chosen;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Moves a post among those a collection's list shows; the same for a member's collection and the site's. */
@Component
public class CollectionOrder {

    private final CollectionPosts posts;

    public CollectionOrder(CollectionPosts posts) {
        this.posts = posts;
    }

    /** Runs in the change that holds the collection. Nothing moves when the post, or the one to go in front of, is not in it. */
    public void move(PostCollection collection, Long articleId, CollectionMove move) {
        var ordered = new ArrayList<>(posts.of(collection).stream().map(Chosen::item).toList());
        int from = indexOf(ordered, articleId);
        if (from < 0) {
            return;
        }
        var item = ordered.remove(from);
        int to = switch (move.to()) {
            case TOP -> 0;
            case UP -> Math.max(from - 1, 0);
            case DOWN -> Math.min(from + 1, ordered.size());
            case BEFORE -> move.before() == null ? ordered.size()
                    : move.before().equals(articleId) ? from : indexOf(ordered, move.before());
        };
        if (to < 0) {
            return;
        }
        ordered.add(to, item);
        for (int place = 0; place < ordered.size(); place++) {
            ordered.get(place).changeSortOrder(place);
        }
    }

    private static int indexOf(List<PostCollectionItem> items, Long articleId) {
        for (int at = 0; at < items.size(); at++) {
            if (items.get(at).getArticleId().equals(articleId)) {
                return at;
            }
        }
        return -1;
    }
}
