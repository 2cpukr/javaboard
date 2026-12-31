package com.javaboard.service.linksummary;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.link.PostLink;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.link.PostLinkRepository;
import com.javaboard.service.board.ArticleCopiedEvent;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleFlagsChangedEvent;
import com.javaboard.service.board.ArticleSavedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Keeps which links stand in which posts ({@link PostLink}) for "오늘의 링크" as the posts change, in the same transaction:
 * those a post shows something under ({@link LinkSummaries#shown}), without the ones its author took off. A post made secret, also by the AI that takes it for an
 * advertisement, loses its links here at once and has them back once it is opened.
 */
@Component
class PostLinkIndex {

    private final PostLinkRepository links;
    private final LinkSummaries summaries;
    private final RemovedLinkSummaries removed;
    private final LinkSummarySettings settings;
    private final ArticleRepository articles;
    private final ApplicationEventPublisher events;

    PostLinkIndex(PostLinkRepository links, LinkSummaries summaries, RemovedLinkSummaries removed, LinkSummarySettings settings,
                  ArticleRepository articles, ApplicationEventPublisher events) {
        this.links = links;
        this.summaries = summaries;
        this.removed = removed;
        this.settings = settings;
        this.articles = articles;
        this.events = events;
    }

    /** A link belongs to the day it was posted, also one an edit puts in an old post. */
    @EventListener
    @Order(ArticleSavedEvent.AFTER_TEXT)
    public void onSaved(ArticleSavedEvent event) {
        read(event.articleId(), article -> Instant.now());
    }

    @EventListener
    public void onFlagsChanged(ArticleFlagsChangedEvent event) {
        read(event.articleId(), Article::getCreatedAt);
    }

    /** After {@link RemovedLinkSummaries#onArticleCopied}. */
    @EventListener
    public void onCopied(ArticleCopiedEvent event) {
        read(event.copyId(), Article::getCreatedAt);
    }

    @EventListener
    public void onDeleting(ArticleDeletingEvent event) {
        if (links.deleteByArticle(event.articleId()) > 0) {
            changed();
        }
    }

    /** The author took what is told of a link off the post. */
    @EventListener
    public void onRemoved(LinkSummaryRemovedEvent event) {
        if (links.deleteFromArticle(event.articleId(), event.addressKey()) > 0) {
            changed();
        }
    }

    private void read(Long articleId, Function<Article, Instant> posted) {
        // Turned off, no new ones come, but what is listed must still go when its post does.
        var before = links.findByArticleId(articleId);
        if (before.isEmpty() && !settings.enabled()) {
            return;
        }
        articles.findById(articleId).ifPresent(article -> replace(article.getBoard(), article, before, posted));
    }

    private void replace(Board board, Article article, List<PostLink> before, Function<Article, Instant> posted) {
        var now = summaries.shown(board, article).stream()
                .collect(Collectors.toMap(link -> LinkSummaries.key(link.address()), Function.identity(), (first, same) -> first));
        if (now.isEmpty() && before.isEmpty()) {
            return;
        }
        now.keySet().removeAll(removed.keys(article.getId()));
        links.deleteAll(before.stream().filter(link -> !now.containsKey(link.getAddressKey())).toList());
        before.forEach(link -> now.remove(link.getAddressKey()));
        now.forEach((key, link) -> links.save(new PostLink(article.getId(), board.getId(), key, link.written(),
                link.address().getHost().toLowerCase(Locale.ROOT), posted.apply(article))));
        // Its title may have changed too.
        changed();
    }

    private void changed() {
        events.publishEvent(new ListedLinksChangedEvent());
    }
}
