package com.javaboard.service.collection;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ListScope;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollectionItem;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.dto.collection.CollectionRow;
import com.javaboard.dto.collection.CollectionScope;
import com.javaboard.dto.common.MoveDirection;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.PostCollectionItemRepository;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.PostTeasers;
import com.javaboard.service.collection.CollectionPosts.Chosen;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Which posts are in a member's collection and in what order: their own posts, on boards that allow it, never secret
 * ones; at most {@value #MAX}, a new one on top. Taking one out leaves the post as it is.
 */
@Service
public class CollectionItems {

    static final int MAX = 100;

    private final PostCollectionItemRepository items;
    private final CollectionEditor editor;
    private final CollectionPosts posts;
    private final ArticleQueryService articles;
    private final PostTeasers teasers;
    private final DisplayTime displayTime;

    public CollectionItems(PostCollectionItemRepository items, CollectionEditor editor, CollectionPosts posts,
                           ArticleQueryService articles, PostTeasers teasers, DisplayTime displayTime) {
        this.items = items;
        this.editor = editor;
        this.posts = posts;
        this.articles = articles;
        this.teasers = teasers;
        this.displayTime = displayTime;
    }

    /** The member's list, every chosen post with who can read it. */
    @Transactional(readOnly = true)
    public List<CollectionRow> rows(PostCollection collection) {
        var chosen = posts.of(collection);
        var pictures = new HashMap<Long, String>();
        chosen.stream().collect(Collectors.groupingBy(Chosen::board)).forEach((board, onBoard) ->
                teasers.pictures(board, onBoard.stream().map(post -> post.post().getId()).toList()).forEach(pictures::put));
        var scopes = posts.scopes(chosen);
        return chosen.stream().map(post -> new CollectionRow(post.post().getId(),
                PostLinks.post(post.board().getCode(), post.post().getId()), post.post().getTitle(), post.board().getName(),
                displayTime.formatDate(post.post().getCreatedAt()), pictures.get(post.post().getId()),
                scopes.get(post.post().getId()), post.allowed())).toList();
    }

    @Transactional(readOnly = true)
    public boolean contains(Long articleId) {
        return items.existsByArticleId(articleId);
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
            if (items.existsByArticleId(articleId)) {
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
    static boolean takes(Board board, ArticleHead post) {
        return takes(board, post.isSecret());
    }

    static boolean takes(Board board, boolean secret) {
        return board.allowsCollection() && !secret && board.getListScope() != ListScope.OWN;
    }

    /** Takes the post out of the member's collection (nothing when it is not there). */
    @Transactional
    public void remove(Long memberId, Long articleId) {
        editor.change(memberId, "post-" + articleId, collection -> items.findByArticleId(articleId)
                .filter(item -> item.getCollectionId().equals(collection.getId())).ifPresent(items::delete));
    }

    /** Moves the post one place among those the member's list shows. */
    @Transactional
    public void move(Long memberId, Long articleId, MoveDirection direction) {
        editor.change(memberId, "order", collection -> {
            var ordered = posts.of(collection).stream().map(Chosen::item).toList();
            ordered.stream().filter(item -> item.getArticleId().equals(articleId)).findFirst()
                    .ifPresent(item -> direction.move(ordered, item, PostCollectionItem::changeSortOrder));
        });
    }

    private static BusinessException refused(HttpStatus status, String message) {
        return new BusinessException(status, message);
    }
}
