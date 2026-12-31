package com.javaboard.service.board;

/**
 * Work waiting on a board for whoever manages it, a line under 할 일 in the menu ({@link BoardTodos}).
 *
 * @param board the board's name
 * @param kind what waits (신고, 답변 대기)
 * @param href the page where it is handled
 */
public record BoardTodo(String board, String kind, long count, String href) {
}
