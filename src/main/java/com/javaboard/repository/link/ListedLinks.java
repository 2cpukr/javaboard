package com.javaboard.repository.link;

import com.javaboard.domain.link.LinkSummary;
import com.javaboard.domain.link.PostLink;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.repository.common.TextMatch;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.JoinType;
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
import java.util.stream.Stream;

/**
 * The links "오늘의 링크" lists, newest first, each once, with the first post it was in: also those nothing is told of
 * (not read yet or not readable, not to be summarised, a summary taken off; user decision 2027-01-01), unless only those
 * with a summary are wanted.
 */
@Repository
public class ListedLinks {

    /** A link in a post with what was written of it; {@code null} when it was not read yet. */
    public record Listed(PostLink link, LinkSummary summary) {
    }

    /**
     * What is listed.
     *
     * @param boards  the boards whose posts count
     * @param told    only those with a summary that is shown
     * @param untold  sites of which no title or summary is shown, with their subdomains
     * @param words   what is searched for in the source, the title and the summary; empty: everything
     * @param hidden  words of which none may be there, for a search
     * @param from    from this time on; {@code null}: from the first
     * @param until   up to but not at this time; {@code null}: to the last
     */
    public record Wanted(List<Long> boards, boolean told, List<String> untold, SearchWords words, Set<String> hidden, Instant from, Instant until) {

        public static Wanted all(List<Long> boards, boolean told, List<String> untold) {
            return new Wanted(boards, told, untold, new SearchWords(List.of()), Set.of(), null, null);
        }

        public Wanted within(Instant from, Instant until) {
            return new Wanted(boards, told, untold, words, hidden, from, until);
        }

        public Wanted searched(SearchWords words, Collection<String> hidden) {
            return new Wanted(boards, told, untold, words, Set.copyOf(hidden), from, until);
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
        private final From<?, LinkSummary> summary;

        private Asked(Class<T> type, Wanted wanted) {
            query = cb.createQuery(type);
            link = query.from(PostLink.class);
            var where = new ArrayList<Predicate>();
            if (wanted.told() || !wanted.words().isEmpty()) {
                // What nothing was written of is not found by words either.
                var written = query.from(LinkSummary.class);
                where.add(cb.equal(written.get("addressKey"), link.get("addressKey")));
                summary = written;
                if (wanted.told()) {
                    where.add(cb.isNotNull(written.get("summary")));
                    where.add(shown(wanted.untold()));
                }
                if (!wanted.words().isEmpty()) {
                    search(wanted, written, where);
                }
            } else {
                var written = link.join(LinkSummary.class, JoinType.LEFT);
                written.on(cb.equal(written.get("addressKey"), link.get("addressKey")));
                summary = written;
            }
            where.add(link.get("boardId").in(wanted.boards()));
            where.add(cb.not(cb.exists(earlier(wanted.boards()))));
            if (wanted.from() != null) {
                where.add(cb.greaterThanOrEqualTo(link.get("listedAt"), wanted.from()));
            }
            if (wanted.until() != null) {
                where.add(cb.lessThan(link.get("listedAt"), wanted.until()));
            }
            query.where(where.toArray(Predicate[]::new));
        }

        private void search(Wanted wanted, Root<LinkSummary> written, List<Predicate> where) {
            where.add(TextMatch.<LinkSummary>everyWord(wanted.words(), List.of(TextMatch.attribute("title"),
                    TextMatch.attribute("summary"), TextMatch.attribute("source"))).toPredicate(written, query, cb));
            for (var place : List.of("title", "summary", "source")) {
                where.add(cb.or(cb.isNull(written.get(place)), TextMatch.noneOf(wanted.hidden(), written, cb, place)));
            }
            // What was once told of a site of which nothing is shown is not found.
            where.add(cb.or(cb.and(cb.isNull(written.get("title")), cb.isNull(written.get("summary"))), shown(wanted.untold())));
        }

        /** Of none of these sites. */
        private Predicate shown(List<String> untold) {
            return cb.and(untold.stream().flatMap(site -> Stream.of(cb.notEqual(link.get("host"), site),
                    cb.notLike(link.get("host"), "%." + site.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"), '\\')))
                    .toArray(Predicate[]::new));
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
