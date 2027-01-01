package com.javaboard.repository.link;

import com.javaboard.domain.link.LinkSummary;
import com.javaboard.domain.link.PostLink;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.repository.common.TextMatch;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * The links "오늘의 링크" lists, newest first: those with a summary, each once, with the first post it was in. Without a
 * summary there is nothing to read of a link (it could not be read, is not to be summarised, or an administrator took a
 * wrong one off).
 */
@Repository
public class ListedLinks {

    /** A link in a post with what was written of it. */
    public record Listed(PostLink link, LinkSummary summary) {
    }

    /**
     * What is listed.
     *
     * @param boards  the boards whose posts count
     * @param leftOut sites left out, with their subdomains
     * @param words   what is searched for in the source, the title and the summary; empty: everything
     * @param hidden  words of which none may be there, for a search
     * @param from    from this time on; {@code null}: from the first
     * @param until   up to but not at this time; {@code null}: to the last
     */
    public record Wanted(List<Long> boards, List<String> leftOut, SearchWords words, Set<String> hidden, Instant from, Instant until) {

        public static Wanted all(List<Long> boards, List<String> leftOut) {
            return new Wanted(boards, leftOut, new SearchWords(List.of()), Set.of(), null, null);
        }

        public Wanted within(Instant from, Instant until) {
            return new Wanted(boards, leftOut, words, hidden, from, until);
        }

        public Wanted searched(SearchWords words, Collection<String> hidden) {
            return new Wanted(boards, leftOut, words, Set.copyOf(hidden), from, until);
        }
    }

    private final EntityManager entityManager;

    public ListedLinks(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public List<Listed> find(Wanted wanted, int offset, int count) {
        if (wanted.boards().isEmpty()) {
            return List.of();
        }
        var asked = new Asked<>(Listed.class, wanted);
        asked.query.select(asked.cb.construct(Listed.class, asked.link, asked.summary))
                .orderBy(asked.cb.desc(asked.link.get("listedAt")), asked.cb.desc(asked.link.get("id")));
        return entityManager.createQuery(asked.query).setFirstResult(offset).setMaxResults(count).getResultList();
    }

    /** How many there are, counted up to {@code most}. */
    public int count(Wanted wanted, int most) {
        if (wanted.boards().isEmpty()) {
            return 0;
        }
        var asked = new Asked<>(Long.class, wanted);
        asked.query.select(asked.link.get("id"));
        return entityManager.createQuery(asked.query).setMaxResults(most).getResultList().size();
    }

    /** When the last of them was posted. */
    public Optional<Instant> last(Wanted wanted) {
        return edge(wanted, asked -> asked.cb.greatest(asked.link.<Instant>get("listedAt")));
    }

    /** When the first of them was posted. */
    public Optional<Instant> first(Wanted wanted) {
        return edge(wanted, asked -> asked.cb.least(asked.link.<Instant>get("listedAt")));
    }

    /** When each was posted, the newest first, {@code most} of them. */
    public List<Instant> times(Wanted wanted, int most) {
        if (wanted.boards().isEmpty()) {
            return List.of();
        }
        var asked = new Asked<>(Instant.class, wanted);
        asked.query.select(asked.link.get("listedAt")).orderBy(asked.cb.desc(asked.link.get("listedAt")));
        return entityManager.createQuery(asked.query).setMaxResults(most).getResultList();
    }

    private Optional<Instant> edge(Wanted wanted, Function<Asked<Instant>, Expression<Instant>> edge) {
        if (wanted.boards().isEmpty()) {
            return Optional.empty();
        }
        var asked = new Asked<>(Instant.class, wanted);
        asked.query.select(edge.apply(asked));
        return Optional.ofNullable(entityManager.createQuery(asked.query).getSingleResult());
    }

    /** A query over the listed links, with nothing selected yet. */
    private final class Asked<T> {

        private final CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        private final CriteriaQuery<T> query;
        private final Root<PostLink> link;
        private final Root<LinkSummary> summary;

        private Asked(Class<T> type, Wanted wanted) {
            query = cb.createQuery(type);
            link = query.from(PostLink.class);
            summary = query.from(LinkSummary.class);
            var where = new ArrayList<Predicate>();
            where.add(cb.equal(summary.get("addressKey"), link.get("addressKey")));
            where.add(cb.isNotNull(summary.get("summary")));
            where.add(link.get("boardId").in(wanted.boards()));
            where.add(cb.not(cb.exists(earlier(wanted.boards()))));
            for (var site : wanted.leftOut()) {
                where.add(cb.notEqual(link.get("host"), site));
                where.add(cb.notLike(link.get("host"), "%." + site.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"), '\\'));
            }
            if (wanted.from() != null) {
                where.add(cb.greaterThanOrEqualTo(link.get("listedAt"), wanted.from()));
            }
            if (wanted.until() != null) {
                where.add(cb.lessThan(link.get("listedAt"), wanted.until()));
            }
            if (!wanted.words().isEmpty()) {
                where.add(TextMatch.<LinkSummary>everyWord(wanted.words(), List.of(TextMatch.attribute("title"),
                        TextMatch.attribute("summary"), TextMatch.attribute("source"))).toPredicate(summary, query, cb));
                where.add(TextMatch.noneOf(wanted.hidden(), summary, cb, "title", "summary"));
                where.add(cb.or(cb.isNull(summary.get("source")), TextMatch.noneOf(wanted.hidden(), summary, cb, "source")));
            }
            query.where(where.toArray(Predicate[]::new));
        }

        /** The same link in an earlier post. */
        private Subquery<Integer> earlier(List<Long> boards) {
            var before = query.subquery(Integer.class);
            var other = before.from(PostLink.class);
            return before.select(cb.literal(1)).where(cb.equal(other.get("addressKey"), link.get("addressKey")),
                    cb.lessThan(other.get("id"), link.get("id")), other.get("boardId").in(boards));
        }
    }
}
