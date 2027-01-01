package com.javaboard.service.linksummary;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.link.LinkSummaryRemoval;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.link.LinkDetailRepository;
import com.javaboard.repository.link.LinkSummaryRemovalRepository;
import com.javaboard.repository.link.LinkSummaryRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.board.ArticleCopiedEvent;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleQueryService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The summaries authors took off their own posts, as a spreadsheet takes a link off a cell (user decision 2026-12-29).
 * The post is not edited: its text and "수정됨" stay as they are, and the same link in other posts keeps its summary.
 * An administrator takes a wrong one off all of them ({@link #removeEverywhere}).
 */
@Service
public class RemovedLinkSummaries {

    private final LinkSummaryRemovalRepository removals;
    private final ArticleQueryService posts;
    private final LinkSummaryRepository summaries;
    private final LinkDetailRepository details;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder audit;
    private final ApplicationEventPublisher events;

    public RemovedLinkSummaries(LinkSummaryRemovalRepository removals, ArticleQueryService posts, LinkSummaryRepository summaries,
                                LinkDetailRepository details, CurrentAdmin currentAdmin, AuditRecorder audit,
                                ApplicationEventPublisher events) {
        this.removals = removals;
        this.posts = posts;
        this.summaries = summaries;
        this.details = details;
        this.currentAdmin = currentAdmin;
        this.audit = audit;
        this.events = events;
    }

    /** Shows the link's address in the member's own post from now on; already so, nothing changes. */
    @Transactional
    public void remove(Board board, Long articleId, Long memberId, String address) {
        var article = posts.lock(board, articleId);
        if (memberId == null || !Objects.equals(article.getAuthorId(), memberId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "내가 쓴 글의 링크 요약만 지울 수 있습니다.");
        }
        var key = LinkSummaries.key(page(article, address));
        if (!keys(articleId).contains(key)) {
            removals.save(new LinkSummaryRemoval(articleId, key));
            events.publishEvent(new LinkSummaryRemovedEvent(articleId, key));
        }
    }

    /**
     * An administrator, whatever menus they have, takes what an AI told of a link's page off every post with that link, for good (user decision
     * 2026-12-31: a wrong one is not made again); where it is from and its title stay.
     */
    @Transactional
    public void removeEverywhere(Board board, Long articleId, String address) {
        currentAdmin.require();
        var page = page(posts.find(board, articleId), address);
        var key = LinkSummaries.key(page);
        summaries.findByAddressKey(key).filter(link -> link.getSummary() != null).ifPresent(link -> {
            link.removeSummary();
            details.deleteByAddressKey(key);
            audit.recordAdminAction(AuditAction.LINK_SUMMARY_REMOVE, String.valueOf(articleId), "site=" + page.getHost());
            events.publishEvent(new ListedLinksChangedEvent());
        });
    }

    /** The page behind a link of the post, given as the post has it. */
    private static URI page(Article article, String address) {
        return LinkSummaries.links(article).stream().filter(link -> link.written().equals(address)).findFirst().map(LinkSummaries.Link::address)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "글에 없는 링크입니다."));
    }

    Set<String> keys(Long articleId) {
        return removals.findByArticleId(articleId).stream().map(LinkSummaryRemoval::getAddressKey).collect(Collectors.toSet());
    }

    /** A copied or moved post is still the author's. Before the copy's links are read ({@link PostLinkIndex}). */
    @EventListener
    @Order(0)
    public void onArticleCopied(ArticleCopiedEvent event) {
        keys(event.sourceId()).forEach(key -> removals.save(new LinkSummaryRemoval(event.copyId(), key)));
    }

    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        removals.deleteByArticle(event.articleId());
    }
}
