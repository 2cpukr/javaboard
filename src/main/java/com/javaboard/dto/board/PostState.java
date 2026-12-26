package com.javaboard.dto.board;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.javaboard.domain.board.ExtraColumn;
import org.springframework.data.jpa.domain.Specification;

import java.util.Set;

/**
 * A state the posts of a board skin are in ({@code BoardSkin.states}, e.g. a trade 판매중, 보류, 끝남): lists narrow to it
 * ({@code ?state=<key>}). The skin keeps it in one of its spare columns, so a list reads no more than that column.
 *
 * @param values what the column holds in this state
 * @param unset  whether posts whose column was never set are in it too
 */
public record PostState(String key, String label, @JsonIgnore ExtraColumn column, @JsonIgnore Set<String> values,
                        @JsonIgnore boolean unset) {

    /** The posts in this state (a notice is in none), for either view of a post ({@code Article}, {@code ArticleSummary}). */
    public <T> Specification<T> where() {
        return (root, query, cb) -> {
            var stored = root.get("extras").get(column.attribute());
            var in = unset ? cb.or(cb.isNull(stored), stored.in(values)) : stored.in(values);
            return cb.and(cb.isFalse(root.get("notice")), in);
        };
    }
}
