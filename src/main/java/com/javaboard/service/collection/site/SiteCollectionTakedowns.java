package com.javaboard.service.collection.site;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.domain.collection.SiteCollectionTakedown;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.dto.collection.SiteCollectionTakedownRow;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.PostCollectionItemRepository;
import com.javaboard.repository.collection.SiteCollectionManagerRepository;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.repository.collection.SiteCollectionTakedownRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.notification.NotificationService;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * 글 내리기 요청: a post's author takes it out of the site's 모음 at once, with nobody's approval, and it is not
 * taken again until they allow it. Every manager is told and finds it on their list; no reason is asked.
 */
@Service
public class SiteCollectionTakedowns {

    static final String SECRET = "비밀글입니다.";
    /** Where a manager's notification leads: the requests. */
    public static final String REQUESTS = "/my/moum/requests";
    /** How many requests the manager's list shows, the newest. */
    static final int LISTED = 100;

    private final SiteCollectionTakedownRepository takedowns;
    private final SiteCollectionRepository collections;
    private final SiteCollectionManagerRepository managers;
    private final PostCollectionItemRepository items;
    private final ArticleQueryService articles;
    private final MemberLookup members;
    private final NotificationService notifications;
    private final AuditRecorder audit;
    private final TakedownPosts posts;

    public SiteCollectionTakedowns(SiteCollectionTakedownRepository takedowns, SiteCollectionRepository collections,
                                   SiteCollectionManagerRepository managers,
                                   PostCollectionItemRepository items, ArticleQueryService articles, MemberLookup members,
                                   NotificationService notifications, AuditRecorder audit, TakedownPosts posts) {
        this.takedowns = takedowns;
        this.collections = collections;
        this.managers = managers;
        this.items = items;
        this.articles = articles;
        this.members = members;
        this.notifications = notifications;
        this.audit = audit;
        this.posts = posts;
    }

    /** Takes the member's own post down; nothing changes when it is not in. */
    @Transactional
    public void takeDown(Long memberId, Board board, Long articleId) {
        requireOwn(memberId, board, articleId);
        // Holds it, so no manager puts the post in at this moment (SiteCollectionPicks.add).
        collections.lock();
        if (!collections.holds(articleId)) {
            return;
        }
        takedowns.save(new SiteCollectionTakedown(articleId, board.getId()));
        items.removeFromSite(articleId);
        managers.findAllByOrderById().forEach(manager -> notifications.notify(manager.getUserId(),
                NotificationType.COLLECTION_TAKEDOWN, memberId, articleId, REQUESTS, null));
        record(memberId, articleId, "down");
    }

    /** Lets managers put the member's post in again; it is not put back by itself. */
    @Transactional
    public void allow(Long memberId, Board board, Long articleId) {
        requireOwn(memberId, board, articleId);
        var down = takedowns.findDownRows(articleId);
        if (!down.isEmpty()) {
            var now = Instant.now();
            down.forEach(row -> row.allow(now));
            record(memberId, articleId, "allowed");
        }
    }

    private void requireOwn(Long memberId, Board board, Long articleId) {
        if (!articles.head(board, articleId).isWrittenBy(memberId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "내가 쓴 글만 내릴 수 있습니다.");
        }
    }

    private void record(Long memberId, Long articleId, String what) {
        audit.recordMemberAction(AuditAction.SITE_COLLECTION_TAKEDOWN, members.requireActive(memberId),
                "post=" + articleId + ", " + what);
    }

    @Transactional(readOnly = true)
    public long count() {
        return takedowns.count();
    }

    /** How many no manager has seen. */
    @Transactional(readOnly = true)
    public long fresh() {
        return takedowns.countBySeenFalse();
    }

    /** The requests, newest first; a post since deleted is left out. */
    @Transactional(readOnly = true)
    public List<SiteCollectionTakedownRow> rows(SiteCollection site) {
        return posts.rows(takedowns.findNewest(Limit.of(LISTED)),
                articleId -> !takedowns.isDown(articleId)
                        && !items.existsByCollectionIdAndArticleId(site.getCollection().getId(), articleId));
    }

    /** A manager has looked at the list. */
    @Transactional
    public void see() {
        takedowns.seeAll();
    }
}
