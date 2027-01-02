package com.javaboard.service.collection;

import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollectionItem;
import com.javaboard.dto.collection.CollectionMove;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.PostCollectionItemRepository;
import com.javaboard.service.collection.CollectionPosts.Chosen;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/** Where a post stands among those of a collection: a new one on top, then moved; the same for a member's collection and the site's. */
@Component
public class CollectionOrder {

    private final CollectionPosts posts;
    private final PostCollectionItemRepository items;

    public CollectionOrder(CollectionPosts posts, PostCollectionItemRepository items) {
        this.posts = posts;
        this.items = items;
    }

    /**
     * Puts the post in, above the others, and tells whether it was not there yet; refused once the collection is full.
     * {@code addedBy}: the 모음 관리자 who does, {@code null} otherwise. Runs in the change that holds the collection, after the caller has made sure that the post may be in it.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean putFirst(PostCollection collection, Long articleId, Long boardId, Long addedBy) {
        if (items.existsByCollectionIdAndArticleId(collection.getId(), articleId)) {
            return false;
        }
        if (items.countByCollectionId(collection.getId()) >= CollectionItems.MAX) {
            throw new BusinessException(HttpStatus.CONFLICT, "모음에는 글을 " + CollectionItems.MAX + "개까지 넣을 수 있습니다.");
        }
        int place = items.findFirstPlace(collection.getId()).map(first -> first - 1).orElse(0);
        items.save(new PostCollectionItem(collection.getId(), articleId, boardId, place, addedBy));
        return true;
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
