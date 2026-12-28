package com.javaboard.repository.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.SearchWords;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Queries of the board search and the site search (standard criteria queries, no database-specific SQL): how many posts
 * match, up to a limit, and the ids of one page of them in an order.
 * <p>
 * Finding a word in the indexes takes milliseconds; what costs is reading the text of every post that has it (load test
 * 2026-12-23: 3 to 10 s for words in half of 300,000 posts). So no query here reads all the matches of a common word
 * when it can stop earlier: a count stops at its limit, a page in the order of time reads the newest posts first and
 * stops when it is full, and a page by relevance starts with the titles.
 */
@Repository
public class ArticleSearchRepository {

    static final int TITLE_WEIGHT = 3;
    static final int CONTENT_WEIGHT = 1;
    /** From this many matches a page is looked for among the first posts of the order before all matches are read. */
    private static final int MANY = 500;
    /** How many posts are read that way, and how many more for each post the page skips or shows. */
    private static final int READ_FIRST = 4_000;
    private static final int READ_PER_POST = 10;
    /** A word on at least this many posts is common; a rarer one has its posts looked up once and for all. */
    private static final int COMMON = 1_000;
    /** So many matches among the posts read first make a search with short words a common one too. */
    private static final int FREQUENT = 50;
    private static final SearchWords NOT_SCORED = new SearchWords(List.of());

    /** The orders a page can be read in from an index: the site search's newest first and a board's list order. */
    public enum PageOrder {
        NEWEST("createdAt", "id"), LIST("threadNo", "replyPath");

        private final String first;
        private final String second;

        PageOrder(String first, String second) {
            this.first = first;
            this.second = second;
        }

        private List<Order> of(Root<Article> post, CriteriaBuilder cb) {
            return this == NEWEST ? List.of(cb.desc(post.get(first)), cb.desc(post.get(second)))
                    : List.of(cb.asc(post.get(first)), cb.asc(post.get(second)));
        }

        /** Posts up to the one with this first key in the order, and those that share it. */
        private Predicate upTo(Object key, Root<Article> post, CriteriaBuilder cb) {
            return this == NEWEST ? cb.greaterThanOrEqualTo(post.get(first), (Instant) key)
                    : cb.lessThanOrEqualTo(post.get(first), (Long) key);
        }
    }

    private final EntityManager entityManager;
    /** How long every post with a search's longer words may be read for its short ones. */
    private final Duration readTime;
    private final int readFirst;
    private final int common;

    @Autowired
    public ArticleSearchRepository(EntityManager entityManager, @Value("${javaboard.search.read-time:5s}") Duration readTime) {
        this(entityManager, readTime, READ_FIRST, COMMON);
    }

    ArticleSearchRepository(EntityManager entityManager, Duration readTime, int readFirst, int common) {
        this.entityManager = entityManager;
        this.readTime = readTime;
        this.readFirst = readFirst;
        this.common = common;
    }

    /**
     * How many posts match, counting only up to {@code limit + 1}, so an answer above {@code limit} means "more than
     * that"; 0 counts all of them.
     */
    public long count(PostSearch search, int limit) {
        return count(search, limit, false);
    }

    /**
     * {@link #count(PostSearch, int)}, at once with the comments when the boards searched have so {@code few} posts that
     * those alone cannot go past the limit. It only tells which way is quicker: the count is the same.
     */
    public long count(PostSearch search, int limit, boolean few) {
        if (search.found() != null) {
            int found = search.found().size();
            return limit > 0 ? Math.min(found, limit + 1) : found;
        }
        var where = search.indexed(search.field());
        if (limit <= 0) {
            return count(where);
        }
        // With comments every comment that has the word is read before the first post is known: often the posts are enough.
        if (search.field() == ArticleSearch.Field.ALL && !few) {
            long inPosts = countUpTo(search.indexed(ArticleSearch.Field.TITLE_CONTENT), limit);
            if (inPosts > limit) {
                return inPosts;
            }
        }
        return countUpTo(where, limit);
    }

    /** How many posts the board has, counting only up to {@code limit + 1}. */
    public long posts(Long boardId, int limit) {
        return countUpTo((root, query, cb) -> cb.equal(root.get("board").get("id"), boardId), limit);
    }

    /** Board id → number of posts matching, every match counted. */
    public Map<Long, Long> countByBoard(PostSearch search) {
        if (search.found() != null) {
            return search.found().values().stream().collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        }
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createTupleQuery();
        var root = query.from(Article.class);
        var board = root.get("board").<Long>get("id");
        var count = cb.count(root);
        query.select(cb.tuple(board, count)).where(search.indexed(search.field()).toPredicate(root, query, cb)).groupBy(board);
        var counts = new HashMap<Long, Long>();
        for (var row : entityManager.createQuery(query).getResultList()) {
            counts.put(row.get(board), row.get(count));
        }
        return counts;
    }

    /**
     * The search with its posts looked up once and for all ({@link PostSearch#found}) when it finds few: the posts with its
     * rarest word when that is a rare one, then those of them that have the others too. A word too short for the indexes is
     * read for in every post that has the others, so such a search is looked up when all its words are common too: once,
     * not again for each count and page. As it is when it finds many.
     *
     * @throws org.springframework.dao.QueryTimeoutException reading for the short words took too long
     *         ({@code javaboard.search.read-time}, 5 s)
     */
    public PostSearch narrowed(PostSearch search) {
        if (search.byAuthor()) {
            return search;
        }
        var rarest = rarest(search);
        if (rarest != null) {
            var posts = firstPosts(search.only(rarest));
            // Else rare in the posts but not in their comments.
            if (posts.size() < common) {
                return search.withFound(search.words().words().size() == 1 ? Map.copyOf(posts) : withEveryWord(search, posts));
            }
        }
        if (!search.shortWords().isEmpty() && !frequent(search)) {
            var posts = firstPosts(search);
            if (posts.size() < common) {
                return search.withFound(Map.copyOf(posts));
            }
        }
        return search;
    }

    /** Whether so many of the newest posts match that a count and a page stop long before the last one. */
    private boolean frequent(PostSearch search) {
        // Without the comments, which take longer to read than the posts.
        var where = search.field() == ArticleSearch.Field.ALL ? ArticleSearch.Field.TITLE_CONTENT : search.field();
        return amongFirst(search, PageOrder.NEWEST, search.reading(where), 0, FREQUENT)
                .filter(found -> found.size() == FREQUENT).isPresent();
    }

    /** The word on the fewest posts, of those the indexes find; {@code null} when all of them are common. */
    private SearchWords rarest(PostSearch search) {
        SearchWords rarest = null;
        long fewest = common;
        for (var word : search.indexedWords().words()) {
            var alone = new SearchWords(List.of(word));
            // Without the comments, which are not counted before all of them are read.
            var where = search.field() == ArticleSearch.Field.COMMENT ? ArticleSearch.Field.COMMENT : ArticleSearch.Field.TITLE_CONTENT;
            long posts = countUpTo(search.onBoards().and(ArticleTextMatch.of(where, alone, null, true, search.boardIds(), List.of())),
                    common - 1);
            if (posts < fewest) {
                fewest = posts;
                rarest = alone;
            }
        }
        return rarest;
    }

    /** The posts the search finds (id → board), no more than would make it a common one. */
    private Map<Long, Long> firstPosts(PostSearch search) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createTupleQuery();
        var root = query.from(Article.class);
        var id = root.<Long>get("id");
        var board = root.get("board").<Long>get("id");
        query.select(cb.tuple(id, board)).where(search.indexed(search.field()).toPredicate(root, query, cb));
        var found = entityManager.createQuery(query).setMaxResults(common);
        if (!search.shortWords().isEmpty()) {
            found.setHint("jakarta.persistence.query.timeout", (int) readTime.toMillis());
        }
        var posts = new HashMap<Long, Long>();
        found.getResultList().forEach(row -> posts.put(row.get(id), row.get(board)));
        return posts;
    }

    /**
     * Those of the posts that have every word. Asked board by board: over many boards at once PostgreSQL looked for the
     * other words in every post before it looked at the ids (load test: 3 s for 700 posts of 300,000).
     */
    private Map<Long, Long> withEveryWord(PostSearch search, Map<Long, Long> posts) {
        var byBoard = posts.entrySet().stream().collect(Collectors.groupingBy(Map.Entry::getValue,
                Collectors.mapping(Map.Entry::getKey, Collectors.toList())));
        var found = new HashMap<Long, Long>();
        byBoard.forEach((board, ids) -> allIds(search.on(board).readingOnly(ids)).forEach(id -> found.put(id, board)));
        return Map.copyOf(found);
    }

    private List<Long> allIds(Specification<Article> where) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(Long.class);
        var root = query.from(Article.class);
        query.select(root.get("id")).where(where.toPredicate(root, query, cb));
        return entityManager.createQuery(query).getResultList();
    }

    /** One page of the matches in this order. {@code matching}: how many there are, as far as known. */
    public List<FoundPost> page(PostSearch search, PageOrder order, long matching, int offset, int limit) {
        return page(search, order, matching, search.indexed(search.field()),
                search.byAuthor() ? null : search.reading(search.field()), offset, limit);
    }

    private List<FoundPost> page(PostSearch search, PageOrder order, long matching, Specification<Article> indexed,
                            Specification<Article> reading, int offset, int limit) {
        if (matching > MANY && reading != null && search.found() == null) {
            var found = amongFirst(search, order, reading, offset, limit);
            if (found.isPresent()) {
                return found.get();
            }
        }
        return ids(indexed, NOT_SCORED, order, offset, limit);
    }

    /**
     * The page, when it can be told from the first posts of the order alone: read one after another, it is full before
     * they end, or they are all there is.
     */
    private Optional<List<FoundPost>> amongFirst(PostSearch search, PageOrder order, Specification<Article> reading, int offset, int limit) {
        var last = keyAt(search, order, readFirst + READ_PER_POST * (offset + limit));
        var found = ids(last == null ? reading : reading.and((root, query, cb) -> order.upTo(last, root, cb)),
                NOT_SCORED, order, offset, limit);
        return last == null || found.size() == limit ? Optional.of(found) : Optional.empty();
    }

    /** The order's first key of the post at this place among all posts of the boards; {@code null} when there are fewer. */
    private Object keyAt(PostSearch search, PageOrder order, int place) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(Object.class);
        var root = query.from(Article.class);
        query.select(root.get(order.first)).where(search.onBoards().toPredicate(root, query, cb)).orderBy(order.of(root, cb));
        return entityManager.createQuery(query).setFirstResult(place).setMaxResults(1).getResultList().stream().findFirst().orElse(null);
    }

    /**
     * One page in relevance order: each word in the title counts {@value #TITLE_WEIGHT}, in the content
     * {@value #CONTENT_WEIGHT}, then newest.
     * <p>
     * With one or two words, posts that have all of them in the title score more than any other, so those are asked for
     * alone first. With one word the posts with it in their content only come next, all alike and so newest first, and
     * last those found only by a comment, which score 0. Several words may be spread over title, content and comments,
     * so past the titles all of it is looked at together, as are a few matches.
     *
     * @param matching how many posts match in all, so nothing more is looked for when every one is found
     *                 ({@link Long#MAX_VALUE} when not known)
     */
    public List<FoundPost> relevant(PostSearch search, long matching, int offset, int limit) {
        int words = search.words().words().size();
        boolean shortWords = !search.shortWords().isEmpty();
        if (words > 2 && !shortWords || matching <= MANY || search.found() != null) {
            return ids(search.indexed(ArticleSearch.Field.ALL), search.words(), PageOrder.NEWEST, offset, limit);
        }
        var inTitle = search.indexed(ArticleSearch.Field.TITLE);
        var found = new ArrayList<>(ids(inTitle, search.words(), PageOrder.NEWEST, offset, limit));
        if (done(found, matching, offset, limit)) {
            return found;
        }
        if (words == 2 && !shortWords) {
            return ids(search.indexed(ArticleSearch.Field.ALL), search.words(), PageOrder.NEWEST, offset, limit);
        }
        long titles = found.isEmpty() && offset > 0 ? count(inTitle) : offset + found.size();
        var notInTitle = notInTitle(search.words());
        if (shortWords) {
            found.addAll(page(search, PageOrder.NEWEST, matching, search.indexed(ArticleSearch.Field.ALL).and(notInTitle),
                    search.reading(ArticleSearch.Field.ALL).and(notInTitle), (int) Math.max(0, offset - titles), limit - found.size()));
            return found;
        }
        found.addAll(page(search, PageOrder.NEWEST, matching, search.indexed(ArticleSearch.Field.CONTENT).and(notInTitle),
                search.reading(ArticleSearch.Field.CONTENT).and(notInTitle), (int) Math.max(0, offset - titles), limit - found.size()));
        if (done(found, matching, offset, limit)) {
            return found;
        }
        long inPosts = found.isEmpty() && offset > 0 ? count(search.indexed(ArticleSearch.Field.TITLE_CONTENT)) : offset + found.size();
        var onlyInComments = search.indexed(ArticleSearch.Field.COMMENT).and(ArticleTextMatch.noneOf(search.words().words()));
        found.addAll(ids(onlyInComments, NOT_SCORED, PageOrder.NEWEST, (int) Math.max(0, offset - inPosts), limit - found.size()));
        return found;
    }

    private static boolean done(List<FoundPost> found, long matching, int offset, int limit) {
        return found.size() == limit || offset + found.size() >= matching;
    }

    /** Not every one of the words. */
    private static Specification<Article> notInTitle(SearchWords words) {
        return (root, query, cb) -> cb.or(words.words().stream()
                .map(word -> cb.notLike(cb.lower(root.get("title")), SearchWords.likePattern(word), '\\')).toArray(Predicate[]::new));
    }

    /**
     * One page, ordered by the score of the words (none: not scored), then by {@code order}. Only the ids and boards are
     * chosen here, so the text of every match is not carried through the sort.
     */
    private List<FoundPost> ids(Specification<Article> where, SearchWords scored, PageOrder order, int offset, int limit) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(FoundPost.class);
        var root = query.from(Article.class);
        query.select(cb.construct(FoundPost.class, root.get("id"), root.get("board").get("id")))
                .where(where.toPredicate(root, query, cb));
        var orders = new ArrayList<Order>();
        if (!scored.isEmpty()) {
            Expression<Integer> score = cb.literal(0);
            for (var word : scored.words()) {
                var pattern = SearchWords.likePattern(word);
                score = cb.sum(score, cb.<Integer>selectCase()
                        .when(cb.like(cb.lower(root.get("title")), pattern, '\\'), TITLE_WEIGHT).otherwise(0));
                score = cb.sum(score, cb.<Integer>selectCase()
                        .when(cb.like(cb.lower(root.get("content")), pattern, '\\'), CONTENT_WEIGHT).otherwise(0));
            }
            orders.add(cb.desc(score));
        }
        orders.addAll(order.of(root, cb));
        query.orderBy(orders);
        return entityManager.createQuery(query).setFirstResult(offset).setMaxResults(limit).getResultList();
    }

    private long count(Specification<Article> where) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(Long.class);
        var root = query.from(Article.class);
        query.select(cb.count(root)).where(where.toPredicate(root, query, cb));
        return entityManager.createQuery(query).getSingleResult();
    }

    private long countUpTo(Specification<Article> where, int limit) {
        var cb = entityManager.getCriteriaBuilder();
        var query = cb.createQuery(Long.class);
        var root = query.from(Article.class);
        query.select(root.get("id")).where(where.toPredicate(root, query, cb));
        return entityManager.createQuery(query).setMaxResults(limit + 1).getResultList().size();
    }

    /** A post as lists read it, with its board, and its plain text. */
    public record WithText(ArticleSummary post, String text) {
    }

    /**
     * These posts with their plain text but not the editor's document, in the same order (one that no longer exists is left
     * out).
     */
    public List<WithText> read(List<FoundPost> posts) {
        if (posts.isEmpty()) {
            return List.of();
        }
        var byId = new HashMap<Long, WithText>();
        // fk(): the post's own board_id. With "a.board.id in" the condition is on the joined board, and PostgreSQL then
        // looks for the ids in every board's partition. column(): ArticleSummary leaves the text out.
        entityManager.createQuery("select a, column(a.content as String) from ArticleSummary a join fetch a.board "
                        + "where fk(a.board) in :boards and a.id in :ids", Object[].class)
                .setParameter("boards", posts.stream().map(FoundPost::boardId).distinct().toList())
                .setParameter("ids", posts.stream().map(FoundPost::id).toList())
                .getResultList().forEach(row -> byId.put(((ArticleSummary) row[0]).getId(),
                        new WithText((ArticleSummary) row[0], (String) row[1])));
        return posts.stream().map(post -> byId.get(post.id())).filter(Objects::nonNull).toList();
    }
}
