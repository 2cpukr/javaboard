package com.javaboard.service.collection.site;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.collection.CollectionMove;
import com.javaboard.dto.collection.SiteCollectionRow;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.PostCollectionItemRepository;
import com.javaboard.repository.collection.SiteCollectionTakedownRepository;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.collection.CollectionItems;
import com.javaboard.service.collection.CollectionOrder;
import com.javaboard.service.collection.CollectionPosts;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.notification.NotificationService;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Which members' posts are in the site's 모음 and in what order: posts of boards that allow it and every member may
 * read, never secret ones nor those their authors took down ({@link SiteCollectionTakedowns}); at most
 * {@value CollectionItems#MAX}, a new one on top. The author is told once.
 */
@Service
public class SiteCollectionPicks {

    private final PostCollectionItemRepository items;
    private final SiteCollectionTakedownRepository takedowns;
    private final SiteCollectionDesk desk;
    private final CollectionPosts posts;
    private final CollectionOrder order;
    private final ArticleQueryService articles;
    private final BoardAccess access;
    private final NotificationService notifications;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;

    public SiteCollectionPicks(PostCollectionItemRepository items, SiteCollectionTakedownRepository takedowns,
                               SiteCollectionDesk desk, CollectionPosts posts, CollectionOrder order, ArticleQueryService articles, BoardAccess access,
                               NotificationService notifications, MemberDisplayNames names, DisplayTime displayTime) {
        this.items = items;
        this.takedowns = takedowns;
        this.desk = desk;
        this.posts = posts;
        this.order = order;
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
        var authors = names.authors(chosen.stream()
                .flatMap(entry -> Stream.of(entry.post().getAuthorId(), entry.item().getAddedBy())).filter(Objects::nonNull).toList());
        return chosen.stream().map(entry -> {
            var post = entry.post();
            var board = entry.board();
            return new SiteCollectionRow(post.getId(), board.getId(), board.getCode(), PostLinks.post(board.getCode(), post.getId()),
                    post.isSecret() ? SiteCollectionTakedowns.SECRET : post.getTitle(), board.getName(),
                    MemberDisplayNames.Author.of(authors, post.getAuthorId()).name(), displayTime.formatDate(post.getCreatedAt()),
                    post.getRecommendCount(), post.getViewCount(), post.isSecret() ? null : pictures.get(post.getId()),
                    scopes.get(post.getId()), entry.allowed() && scopes.get(post.getId()).everyMember(), SiteCollectionRow.State.IN,
                    Optional.ofNullable(authors.get(entry.item().getAddedBy())).filter(adder -> !adder.gone())
                            .map(MemberDisplayNames.Author::name).orElse(null));
        }).toList();
    }

    @Transactional
    public void add(String boardCode, Long articleId, Authentication manager) {
        Board board = access.openReadable(boardCode, manager);
        var post = articles.head(board, articleId);
        var refusal = posts.refusal(board, post.isSecret());
        if (refusal != null) {
            throw refused(refusal);
        }
        desk.change("post+" + articleId, site -> {
            // Read once it is held: an author taking the post down holds it (SiteCollectionTakedowns).
            if (takedowns.isDown(articleId)) {
                throw refused("글쓴이가 내린 글입니다. 글쓴이가 다시 허용하면 넣을 수 있습니다.");
            }
            var adder = SiteCollectionDesk.memberId().orElse(null);
            if (order.putFirst(site.getCollection(), articleId, board.getId(), adder)) {
                notifications.notifyOnce(post.getAuthorId(), NotificationType.COLLECTION_PICKED, adder, articleId,
                        PostLinks.post(board.getCode(), articleId), site.getTitle());
            }
        });
    }

    @Transactional
    public void remove(Long articleId) {
        desk.change("post-" + articleId, site ->
                items.findByCollectionIdAndArticleId(site.getCollection().getId(), articleId).ifPresent(items::delete));
    }

    /** Moves the post among those the list shows. */
    @Transactional
    public void move(Long articleId, CollectionMove move) {
        desk.change("order", site -> order.move(site.getCollection(), articleId, move));
    }

    private static BusinessException refused(String message) {
        return new BusinessException(HttpStatus.CONFLICT, message);
    }
}
