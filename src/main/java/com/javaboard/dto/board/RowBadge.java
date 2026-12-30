package com.javaboard.dto.board;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A short mark a board skin puts after a post's title in the basic list ({@code rowBadges}, by post id, from
 * {@code BoardSkin.rowBadges}): e.g. a Q&A question's reward or "채택됨".
 *
 * @param done   drawn as finished (grey) rather than open (brown)
 * @param letter for a post that is past: the letter of a small square before its title, in place of the mark after it, and
 *               the whole row is faint (user decision 2026-12-30, 중고장터); {@code null}: the mark after the title
 */
public record RowBadge(String text, boolean done, String letter) {

    public RowBadge(String text, boolean done) {
        this(text, done, null);
    }

    /** Whether each question of the list was answered ({@code answered}: ids of the answered ones). */
    public static Map<Long, RowBadge> answers(ArticleListView list, Set<Long> answered) {
        return list.rows().stream().map(ArticleRow::id).collect(Collectors.toMap(id -> id,
                id -> answered.contains(id) ? new RowBadge("답변 완료", true) : new RowBadge("답변 대기", false)));
    }
}
