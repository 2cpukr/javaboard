package com.javaboard.service.collection;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollectionItem;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.dto.collection.CollectionMove;
import com.javaboard.dto.collection.CollectionRow;
import com.javaboard.dto.collection.CollectionScope;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.PostCollectionItemRepository;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.collection.CollectionPosts.Chosen;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.function.Predicate;

/**
 * Which posts are in a member's collection and in what order: their own posts, on boards that allow it, never secret
 * ones; at most {@value #MAX}, a new one on top. Taking one out leaves the post as it is.
 */
@Service
public class CollectionItems {

    public static final int MAX = 100;

    private final PostCollectionItemRepository items;
    private final CollectionEditor editor;
    private final CollectionPosts posts;
    private final CollectionOrder order;
    private final ArticleQueryService articles;
    private final DisplayTime displayTime;

    public CollectionItems(PostCollectionItemRepository items, CollectionEditor editor, CollectionPosts posts,
                           CollectionOrder order, ArticleQueryService articles, DisplayTime displayTime) {
        this.items = items;
        this.editor = editor;
        this.posts = posts;
        this.order = order;
        this.articles = articles;
        this.displayTime = displayTime;
    }

    /** The member's list, every chosen post with who can read it. */
    @Transactional(readOnly = true)
    public List<CollectionRow> rows(PostCollection collection) {
        return rows(posts.of(collection), articleId -> true);
    }

    /** These posts as the lists show them; {@code in} says which are in the collection. */
    List<CollectionRow> rows(List<Chosen> listed, Predicate<Long> in) {
        var pictures = posts.pictures(listed);
        var scopes = posts.scopes(listed);
        return listed.stream().map(entry -> {
            var post = entry.post();
            var board = entry.board();
            return new CollectionRow(post.getId(), board.getCode(), PostLinks.post(board.getCode(), post.getId()), post.getTitle(),
                    board.getName(), displayTime.formatDate(post.getCreatedAt()), pictures.get(post.getId()),
                    scopes.get(post.getId()), entry.allowed(), in.test(post.getId()));
        }).toList();
    }

    @Transactional(readOnly = true)
    public long count(PostCollection collection) {
        return items.countByCollectionId(collection.getId());
    }

    @Transactional(readOnly = true)
    public boolean contains(Long articleId) {
        return items.isInMembers(articleId);
    }

    /** Puts the member's post in; tells who can read it there. Nothing changes when it is in already. */
    @Transactional
    public CollectionScope add(Long memberId, Board board, Long articleId) {
        var post = articles.head(board, articleId);
        if (!post.isWrittenBy(memberId)) {
            throw refused(HttpStatus.FORBIDDEN, "내가 쓴 글만 모음에 넣을 수 있습니다.");
        }
        if (!takes(board, post)) {
            throw refused(HttpStatus.CONFLICT, post.isSecret() ? "비밀글은 모음에 넣을 수 없습니다."
                    : "이 게시판의 글은 모음에 넣을 수 없습니다.");
        }
        editor.change(memberId, "post+" + articleId, collection -> {
            if (items.existsByCollectionIdAndArticleId(collection.getId(), articleId)) {
                return;
            }
            if (items.countByCollectionId(collection.getId()) >= MAX) {
                throw refused(HttpStatus.CONFLICT, "모음에는 글을 " + MAX + "개까지 넣을 수 있습니다.");
            }
            int place = items.findFirstPlace(collection.getId()).map(first -> first - 1).orElse(0);
            items.save(new PostCollectionItem(collection.getId(), articleId, board.getId(), place));
            collection.postAdded();
        });
        return posts.scope(board, false);
    }

    /** Whether a post of this board may be put in: the board allows it, and others than its author can read it. */
    public static boolean takes(Board board, ArticleHead post) {
        return takes(board, post.isSecret());
    }

    static boolean takes(Board board, boolean secret) {
        return board.allowsCollection() && !secret && board.getListScope() != ListScope.OWN;
    }

    /** Takes the post out of the member's collection (nothing when it is not there). */
    @Transactional
    public void remove(Long memberId, Long articleId) {
        editor.change(memberId, "post-" + articleId, collection ->
                items.findByCollectionIdAndArticleId(collection.getId(), articleId).ifPresent(items::delete));
    }

    /** Moves the post among those the member's list shows. */
    @Transactional
    public void move(Long memberId, Long articleId, CollectionMove move) {
        editor.change(memberId, "order", collection -> order.move(collection, articleId, move));
    }

    private static BusinessException refused(HttpStatus status, String message) {
        return new BusinessException(status, message);
    }
}
