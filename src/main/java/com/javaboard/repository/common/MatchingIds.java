package com.javaboard.repository.common;

import org.springframework.data.jpa.domain.Specification;

/**
 * Lists read a read-only summary entity (a table's columns without its text, such as {@code ArticleSummary}) while a
 * search may still look at the text: the search matches on the whole entity in a subquery and the list takes the
 * rows whose id is among the matches, so the page itself never reads the text.
 */
public final class MatchingIds {

    private MatchingIds() {
    }

    /** Rows of the summary whose {@code id} is the id of an {@code entity} row that {@code where} matches. */
    public static <S, E> Specification<S> of(Class<E> entity, Specification<E> where) {
        return (root, query, cb) -> {
            var matching = query.subquery(Long.class);
            var row = matching.from(entity);
            matching.select(row.get("id")).where(where.toPredicate(row, query, cb));
            return root.get("id").in(matching);
        };
    }
}
