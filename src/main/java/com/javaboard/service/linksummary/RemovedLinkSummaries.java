package com.javaboard.service.linksummary;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.link.LinkSummaryRemoval;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.link.LinkSummaryRemovalRepository;
import com.javaboard.service.board.ArticleCopiedEvent;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleQueryService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The summaries authors took off their own posts, as a spreadsheet takes a link off a cell (user decision 2026-12-29).
 * The post is not edited: its text and "수정됨" stay as they are, and the same link in other posts keeps its summary.
 */
@Service
public class RemovedLinkSummaries {

    private final LinkSummaryRemovalRepository removals;
    private final ArticleQueryService posts;
    private final ApplicationEventPublisher events;

    public RemovedLinkSummaries(LinkSummaryRemovalRepository removals, ArticleQueryService posts, ApplicationEventPublisher events) {
        this.removals = removals;
        this.posts = posts;
        this.events = events;
    }

    /** Shows the link's address in the member's own post from now on; already so, nothing changes. */
    @Transactional
    public void remove(Board board, Long articleId, Long memberId, String address) {
        var article = posts.lock(board, articleId);
        if (memberId == null || !Objects.equals(article.getAuthorId(), memberId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "내가 쓴 글의 링크 요약만 지울 수 있습니다.");
        }
        var key = LinkSummaries.links(article).stream().filter(link -> link.written().equals(address)).findFirst()
                .map(link -> LinkSummaries.key(link.address()))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "글에 없는 링크입니다."));
        if (!keys(articleId).contains(key)) {
            removals.save(new LinkSummaryRemoval(articleId, key));
            events.publishEvent(new LinkSummaryRemovedEvent(articleId, key));
        }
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
