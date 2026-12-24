package com.javaboard.service.collection.site;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.collection.PostCollectionItem;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.collection.SiteCollectionRow;
import com.javaboard.dto.common.MoveDirection;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.PostCollectionItemRepository;
import com.javaboard.repository.collection.SiteCollectionTakedownRepository;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.collection.CollectionItems;
import com.javaboard.service.collection.CollectionPosts;
import com.javaboard.service.collection.CollectionPosts.Chosen;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.notification.NotificationService;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/**
 * Which members' posts are in a site collection and in what order: posts of boards that allow it and that the manager may
 * read, never secret ones nor those their authors took down ({@link SiteCollectionTakedowns}); at most
 * {@value CollectionItems#MAX}, a new one on top. The author is told once.
 */
@Service
public class SiteCollectionPicks {

    private final PostCollectionItemRepository items;
    private final SiteCollectionTakedownRepository takedowns;
    private final SiteCollectionDesk desk;
    private final CollectionPosts posts;
    private final ArticleQueryService articles;
    private final BoardAccess access;
    private final NotificationService notifications;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;

    public SiteCollectionPicks(PostCollectionItemRepository items, SiteCollectionTakedownRepository takedowns,
                               SiteCollectionDesk desk, CollectionPosts posts, ArticleQueryService articles, BoardAccess access,
                               NotificationService notifications, MemberDisplayNames names, DisplayTime displayTime) {
        this.items = items;
        this.takedowns = takedowns;
        this.desk = desk;
        this.posts = posts;
        this.articles = articles;
        this.access = access;
        this.notifications = notifications;
        this.names = names;
        this.displayTime = displayTime;
    }

    /** How many posts are in it. */
    @Transactional(readOnly = true)
    public long count(SiteCollection site) {
        return items.countByCollectionId(site.getCollection().getId());
    }

    /** Every post in it, in order, with who can read it. */
    @Transactional(readOnly = true)
    public List<SiteCollectionRow> rows(SiteCollection site) {
        var chosen = posts.of(site.getCollection());
        var pictures = posts.pictures(chosen);
        var scopes = posts.scopes(chosen);
        var authors = names.authors(chosen.stream().map(post -> post.post().getAuthorId()).filter(Objects::nonNull).toList());
        return chosen.stream().map(entry -> {
            var post = entry.post();
            var board = entry.board();
            return new SiteCollectionRow(post.getId(), board.getId(), board.getCode(), PostLinks.post(board.getCode(), post.getId()),
                    post.isSecret() ? SiteCollectionTakedowns.SECRET : post.getTitle(), board.getName(),
                    MemberDisplayNames.Author.of(authors, post.getAuthorId()).name(), displayTime.formatDate(post.getCreatedAt()),
                    post.getRecommendCount(), post.getViewCount(), post.isSecret() ? null : pictures.get(post.getId()),
                    scopes.get(post.getId()), entry.allowed() && !post.isSecret(), SiteCollectionRow.State.IN);
        }).toList();
    }

    @Transactional
    public void add(Long id, String boardCode, Long articleId, Authentication manager) {
        Board board = access.openReadable(boardCode, manager);
        var post = articles.head(board, articleId);
        if (!CollectionItems.takes(board, post)) {
            throw refused(post.isSecret() ? "비밀글은 모음에 넣을 수 없습니다." : "이 게시판의 글은 모음에 넣을 수 없습니다.");
        }
        desk.change(id, "post+" + articleId, site -> {
            // Read once the collection is held: an author taking the post down holds them all (SiteCollectionTakedowns).
            if (takedowns.isDown(articleId)) {
                throw refused("글쓴이가 내린 글입니다. 글쓴이가 다시 허용하면 넣을 수 있습니다.");
            }
            var collectionId = site.getCollection().getId();
            if (items.existsByCollectionIdAndArticleId(collectionId, articleId)) {
                return;
            }
            if (items.countByCollectionId(collectionId) >= CollectionItems.MAX) {
                throw refused("모음에는 글을 " + CollectionItems.MAX + "개까지 넣을 수 있습니다.");
            }
            int place = items.findFirstPlace(collectionId).map(first -> first - 1).orElse(0);
            items.save(new PostCollectionItem(collectionId, articleId, board.getId(), place));
            notifications.notifyOnce(post.getAuthorId(), NotificationType.COLLECTION_PICKED, site.getManagerId(), articleId,
                    PostLinks.post(board.getCode(), articleId), site.getTitle());
        });
    }

    @Transactional
    public void remove(Long id, Long articleId) {
        desk.change(id, "post-" + articleId, site ->
                items.findByCollectionIdAndArticleId(site.getCollection().getId(), articleId).ifPresent(items::delete));
    }

    /** One place up or down among those the list shows. */
    @Transactional
    public void move(Long id, Long articleId, MoveDirection direction) {
        desk.change(id, "order", site -> {
            var ordered = posts.of(site.getCollection()).stream().map(Chosen::item).toList();
            ordered.stream().filter(item -> item.getArticleId().equals(articleId)).findFirst()
                    .ifPresent(item -> direction.move(ordered, item, PostCollectionItem::changeSortOrder));
        });
    }

    @Transactional
    public void moveToTop(Long id, Long articleId) {
        desk.change(id, "order", site -> {
            var collectionId = site.getCollection().getId();
            items.findByCollectionIdAndArticleId(collectionId, articleId).ifPresent(item ->
                    items.findFirstPlace(collectionId).ifPresent(first -> item.changeSortOrder(first - 1)));
        });
    }

    private static BusinessException refused(String message) {
        return new BusinessException(HttpStatus.CONFLICT, message);
    }
}
