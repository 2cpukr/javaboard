package com.javaboard.service.admin.dashboard;

/**
 * Something waiting for the signed-in administrator, on the dashboard's 할 일 line.
 *
 * @param name what it is, e.g. {@code 신고} or an inquiry board's name
 * @param count how many wait (more than 0)
 * @param href the list where they are handled
 */
public record AdminTodo(String name, long count, String href) {
}
