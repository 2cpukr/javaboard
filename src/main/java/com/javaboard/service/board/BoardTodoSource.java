package com.javaboard.service.board;

import com.javaboard.repository.board.BoardEntry;

import java.util.Map;

/**
 * A feature with work that waits for a board's managers (reports, questions without an answer): one bean per feature (a
 * site's or module's too, in the order of {@code @Order}), a line per board under 할 일 in the menu ({@link BoardTodos}).
 * The feature says {@link BoardTodos#changed()} when its work comes in or is done.
 */
public interface BoardTodoSource {

    /** What waits, in a word or two (신고, 답변 대기), written before the number. */
    String kind();

    /** The page where the board's managers handle it; {@code null} when the board has no such work (any more). */
    String handledAt(BoardEntry board);

    /** How much waits on each board, by board id; boards where nothing waits may be left out. */
    Map<Long, Long> waitingByBoard();

    /** Something came in or was done ({@link BoardTodos#changed}): numbers the feature keeps in memory are no longer right. */
    default void forget() {
    }
}
