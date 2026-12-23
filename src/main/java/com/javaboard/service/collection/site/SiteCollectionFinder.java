package com.javaboard.service.collection.site;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.collection.PostCollectionItem;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.board.PostLinks;
import com.javaboard.dto.collection.CollectionScope;
import com.javaboard.dto.collection.SiteCollectionRow;
import com.javaboard.dto.collection.SiteCollectionSearch;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.collection.PostCollectionItemRepository;
import com.javaboard.repository.collection.SiteCollectionTakedownRepository;
import com.javaboard.repository.common.TextMatch;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.board.PostTeasers;
import com.javaboard.service.collection.CollectionPosts;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Finds posts to put in a site collection: on the open boards that allow it and that the manager may read, never secret
 * ones, by the words of their title, their author's nickname or their address.
 */
@Service
public class SiteCollectionFinder {

    static final int PAGE_SIZE = 20;
    /** A post's address as copied from the browser. */
    private static final Pattern ADDRESS = Pattern.compile("^(?:https?://[^/]+)?/?(?:[^?#]*/)?boards/([^/?#]+)/(\\d{1,18})(?:[/?#].*)?$");

    private final ArticleSummaryRepository summaries;
    private final PostCollectionItemRepository items;
    private final SiteCollectionTakedownRepository takedowns;
    private final BoardAccess access;
    private final BoardDirectory boards;
    private final PostTeasers posts;
    private final CollectionPosts collectionPosts;
    private final MemberDisplayNames names;
    private final DisplayTime displayTime;

    public SiteCollectionFinder(ArticleSummaryRepository summaries, PostCollectionItemRepository items,
                                SiteCollectionTakedownRepository takedowns, BoardAccess access, BoardDirectory boards,
                                PostTeasers posts, CollectionPosts collectionPosts, MemberDisplayNames names,
                                DisplayTime displayTime) {
        this.summaries = summaries;
        this.items = items;
        this.takedowns = takedowns;
        this.access = access;
        this.boards = boards;
        this.posts = posts;
        this.collectionPosts = collectionPosts;
        this.names = names;
        this.displayTime = displayTime;
    }

    /** The boards whose posts this manager may put in: open, allowing it, readable and showing every member's posts. */
    @Transactional(readOnly = true)
    public List<BoardMenu.Item> boards(Authentication manager) {
        return access.readable(manager).stream().flatMap(group -> group.boards().stream())
                .filter(BoardMenu.Item::everyPost)
                .filter(board -> boards.byId(board.id()).filter(entry -> entry.collection()).isPresent()).toList();
    }

    /** One page (from 1) of what is found. */
    @Transactional(readOnly = true)
    public Page<SiteCollectionRow> find(SiteCollection site, SiteCollectionSearch search, int page, Authentication manager) {
        var open = boards(manager).stream().filter(board -> search.board() == null || board.code().equals(search.board()))
                .collect(Collectors.toMap(BoardMenu.Item::id, BoardMenu.Item::code));
        var paged = PageRequest.of(PageNavigation.index(page), PAGE_SIZE,
                Sort.by(Sort.Order.desc(search.order().property()), Sort.Order.desc("id")));
        if (open.isEmpty()) {
            return Page.empty(paged);
        }
        var found = summaries.findAll(among(open).and(asked(search, open)), paged);
        return rows(site, found);
    }

    private static Specification<ArticleSummary> among(Map<Long, String> open) {
        return (post, query, cb) -> cb.and(post.get("board").get("id").in(open.keySet()), cb.isFalse(post.get("secret")));
    }

    private Specification<ArticleSummary> asked(SiteCollectionSearch search, Map<Long, String> open) {
        var address = ADDRESS.matcher(search.q());
        if (address.matches()) {
            // That one post, however old.
            var id = Long.valueOf(address.group(2));
            var boardId = open.entrySet().stream().filter(board -> board.getValue().equals(address.group(1)))
                    .map(Map.Entry::getKey).findFirst().orElse(-1L);
            return (post, query, cb) -> cb.and(cb.equal(post.get("board").get("id"), boardId), cb.equal(post.get("id"), id));
        }
        Specification<ArticleSummary> asked = Specification.unrestricted();
        if (search.period().days() > 0) {
            var since = Instant.now().minus(Duration.ofDays(search.period().days()));
            asked = asked.and((post, query, cb) -> cb.greaterThanOrEqualTo(post.get("createdAt"), since));
        }
        if (search.q().isEmpty()) {
            return asked;
        }
        Specification<ArticleSummary> named = TextMatch.everyWord(SearchWords.of(search.words()),
                List.of(TextMatch.attribute("title")));
        var author = names.idOf(search.words()).orElse(null);
        return asked.and(author == null ? named
                : named.or((post, query, cb) -> cb.equal(post.get("author").get("id"), author)));
    }

    private Page<SiteCollectionRow> rows(SiteCollection site, Page<ArticleSummary> found) {
        var ids = found.map(ArticleSummary::getId).toSet();
        if (ids.isEmpty()) {
            return found.map(post -> null);
        }
        var in = items.findByCollectionIdOrderBySortOrderAscIdDesc(site.getCollection().getId()).stream()
                .map(PostCollectionItem::getArticleId).collect(Collectors.toSet());
        var down = takedowns.findDown(ids);
        var authors = names.authors(found.stream().map(ArticleSummary::getAuthorId).filter(Objects::nonNull).toList());
        var ofBoard = new HashMap<Long, Board>();
        var scopes = new HashMap<Long, CollectionScope>();
        var pictures = new HashMap<Long, String>();
        found.stream().collect(Collectors.groupingBy(post -> post.getBoard().getId())).forEach((id, onBoard) ->
                boards.byId(id).flatMap(entry -> boards.withSettings(entry.code())).ifPresent(board -> {
                    ofBoard.put(id, board);
                    scopes.put(id, collectionPosts.scope(board, false));
                    pictures.putAll(posts.pictures(board, onBoard.stream().map(ArticleSummary::getId).toList()));
                }));
        return found.map(post -> {
            var board = ofBoard.get(post.getBoard().getId());
            return new SiteCollectionRow(post.getId(), board.getId(), board.getCode(), PostLinks.post(board.getCode(), post.getId()),
                    post.getTitle(), board.getName(), MemberDisplayNames.Author.of(authors, post.getAuthorId()).name(),
                    displayTime.formatDate(post.getCreatedAt()), post.getRecommendCount(), post.getViewCount(),
                    pictures.get(post.getId()), scopes.get(board.getId()), true,
                    down.contains(post.getId()) ? SiteCollectionRow.State.DOWN
                            : in.contains(post.getId()) ? SiteCollectionRow.State.IN : SiteCollectionRow.State.FREE);
        });
    }
}
