package com.javaboard.service.linksummary;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.common.Sha256;
import com.javaboard.domain.link.LinkSummary;
import com.javaboard.dto.board.LinkBox;
import com.javaboard.dto.board.LinkBoxes;
import com.javaboard.dto.board.VideoLink;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.link.LinkSummaryRepository;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.PostLinks;
import com.javaboard.service.mail.MailSettings;
import com.javaboard.service.outbox.OutboxQueue;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The AI summaries of the links in posts (docs/features/05-link-summaries.md). A saved post's links that stand alone on a
 * line are queued ({@link LinkSummaryWriter} reads and summarises them after the commit); a post shows those that are
 * ready, and whoever may read the post sees them. Always made where every member may read, in secret posts too (user
 * decision 2027-01-02); on a board for chosen levels or groups, or of one's own posts only, a link is not even opened.
 */
@Component
public class LinkSummaries implements PostLinks {

    /** Links of one post at most. */
    static final int MAX_LINKS = 3;

    private final LinkSummaryRepository summaries;
    private final RemovedLinkSummaries removed;
    private final LinkSummarySettings settings;
    private final ArticleRepository articles;
    private final BoardAccess access;
    private final MailSettings site;
    private final OutboxQueue queue;
    private final AiChat ai;
    private final LinkPages pages;

    LinkSummaries(LinkSummaryRepository summaries, RemovedLinkSummaries removed, LinkSummarySettings settings, ArticleRepository articles,
                         BoardAccess access, MailSettings site, OutboxQueue queue, AiChat ai, LinkPages pages) {
        this.summaries = summaries;
        this.removed = removed;
        this.settings = settings;
        this.articles = articles;
        this.access = access;
        this.site = site;
        this.queue = queue;
        this.ai = ai;
        this.pages = pages;
    }

    @EventListener
    @Order(ArticleSavedEvent.AFTER_TEXT)
    public void onSaved(ArticleSavedEvent event) {
        if (!settings.enabled() || !ai.configured(settings.model())) {
            return;
        }
        articles.findById(event.articleId()).ifPresent(article ->
                shown(event.board(), article).forEach(link -> queue.add(LinkSummaryWriter.KIND, link.address().toString())));
    }

    @Override
    public List<LinkBox> of(Board board, Article article) {
        if (!settings.enabled()) {
            return List.of();
        }
        var links = shown(board, article);
        if (links.isEmpty()) {
            return List.of();
        }
        var written = summaries.findWritten(links.stream().map(link -> key(link.address())).toList())
                .stream().collect(Collectors.toMap(LinkSummary::getAddressKey, Function.identity()));
        if (!written.isEmpty()) {
            written.keySet().removeAll(removed.keys(article.getId()));
        }
        return links.stream().filter(link -> written.containsKey(key(link.address()))).map(link -> {
            var summary = written.get(key(link.address()));
            if (pages.posts(link.address())) {
                return LinkBox.author(link.written(), summary.getSource(), summary.getId());
            }
            return new LinkBox(link.written(), Optional.ofNullable(summary.getSource()).orElseGet(() -> PageSource.named(link.address().getHost())), summary.getTitle(), summary.getSummary(),
                    settings.detail() && summary.isForeignPage(), summary.getId());
        }).toList();
    }

    @Override
    public Optional<List<String>> withoutSummary(Board board) {
        return settings.enabled() && ai.configured(settings.model()) && access.membersRead(board)
                ? Optional.of(Stream.concat(settings.withoutSummary().stream(), VideoLink.Site.allHosts().stream()).distinct().toList())
                : Optional.empty();
    }

    /** The page behind a link that its post tells more of in Korean ({@link LinkBox#more}); any other is not found. */
    URI detailed(Board board, Long articleId, String written) {
        return articles.findById(articleId).filter(article -> article.getBoard().getId().equals(board.getId()))
                .filter(article -> of(board, article).stream().anyMatch(box -> box.more() && box.address().equals(written)))
                .flatMap(article -> PageReader.checked(written))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "자세히 볼 수 있는 링크가 아닙니다."));
    }

    static String key(URI address) {
        return Sha256.hex(address.toString());
    }

    /** A link as its post has it, and the address to read. */
    record Link(String written, URI address) {
    }

    /** The post's links that could be summarised: alone on a line, and not a video, which has a player. */
    static List<Link> links(Article article) {
        return LinkBoxes.alone(article.getContent()).stream()
                .filter(written -> VideoLink.parse(written).isEmpty() && VideoLink.shortAddress(written).isEmpty())
                .flatMap(written -> PageReader.checked(written).map(address -> new Link(written, address)).stream()).toList();
    }

    /** Those to summarise and show: not of this site or one left out. Secret posts have them too, for who may read them. */
    List<Link> shown(Board board, Article article) {
        return open(board, article, link -> !settings.excludes(link.address().getHost()));
    }

    /** Those "오늘의 링크" lists: none of a secret post; also of the sites left out, of which only the address is shown there. */
    List<Link> listed(Board board, Article article) {
        return article.isSecret() ? List.of() : open(board, article, link -> true);
    }

    private List<Link> open(Board board, Article article, Predicate<Link> wanted) {
        var own = ownHost();
        var links = links(article).stream().filter(link -> !link.address().getHost().equalsIgnoreCase(own)).filter(wanted).limit(MAX_LINKS).toList();
        return links.isEmpty() || access.membersRead(board) ? links : List.of();
    }

    private String ownHost() {
        return Optional.ofNullable(site.siteUrl()).filter(url -> !url.isBlank()).map(url -> URI.create(url).getHost()).orElse("");
    }
}
