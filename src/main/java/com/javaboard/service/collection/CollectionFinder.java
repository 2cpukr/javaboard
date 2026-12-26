package com.javaboard.service.collection;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollectionItem;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.collection.CollectionPostSearch;
import com.javaboard.dto.collection.CollectionRow;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.collection.PostCollectionItemRepository;
import com.javaboard.repository.common.TextMatch;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** The member's own posts that may go into their collection, newest first: on the boards that allow it, never secret ones. */
@Service
public class CollectionFinder {

    static final int PAGE_SIZE = 20;

    private final CollectionBoards boards;
    private final ArticleSummaryRepository summaries;
    private final PostCollectionItemRepository items;
    private final CollectionItems rows;
    private final CollectionPosts posts;

    public CollectionFinder(CollectionBoards boards, ArticleSummaryRepository summaries, PostCollectionItemRepository items,
                            CollectionItems rows, CollectionPosts posts) {
        this.boards = boards;
        this.summaries = summaries;
        this.items = items;
        this.rows = rows;
        this.posts = posts;
    }

    /** One page (from 1) of them; {@code collection} is {@code null} before the member has one. */
    @Transactional(readOnly = true)
    public Page<CollectionRow> find(Long memberId, PostCollection collection, CollectionPostSearch search, int page,
                                    Authentication member) {
        var paged = PageRequest.of(PageNavigation.index(page), PAGE_SIZE,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        var open = boards.open(member).stream().map(BoardMenu.Item::id).toList();
        if (open.isEmpty()) {
            return Page.empty(paged);
        }
        Specification<ArticleSummary> asked = (post, query, cb) -> cb.and(cb.equal(post.get("author").get("id"), memberId),
                post.get("board").get("id").in(open), cb.isFalse(post.get("secret")));
        if (search.active()) {
            asked = asked.and(TextMatch.everyWord(search.words(), List.of(TextMatch.attribute("title"))));
        }
        var found = summaries.findAll(asked, paged);
        Set<Long> in = collection == null || found.isEmpty() ? Set.of()
                : items.findByCollectionIdOrderBySortOrderAscIdDesc(collection.getId()).stream()
                .map(PostCollectionItem::getArticleId).collect(Collectors.toSet());
        var shown = rows.rows(posts.found(found.getContent()), in::contains).iterator();
        return found.map(post -> shown.next());
    }
}
