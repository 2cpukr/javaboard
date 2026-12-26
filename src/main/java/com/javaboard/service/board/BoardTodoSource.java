package com.javaboard.service.board;

import java.util.Map;

/**
 * A feature with work that waits for a board's managers (reports, questions without an answer): one bean per feature (a
 * site's or module's too), added up per board for the number next to the board's name in the menu ({@link BoardTodos}).
 * The feature says {@link BoardTodos#changed()} when its work comes in or is done.
 */
public interface BoardTodoSource {

    /** How much waits on each board, by board id; boards where nothing waits may be left out. */
    Map<Long, Long> waitingByBoard();

    /** Something came in or was done ({@link BoardTodos#changed}): numbers the feature keeps in memory are no longer right. */
    default void forget() {
    }
}
