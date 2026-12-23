package com.javaboard.service.admin.dashboard;

import java.util.List;

/**
 * A feature with work that waits for administrators: one bean per feature (a site's or module's too), each asking for
 * what the signed-in administrator may handle. Shown on the dashboard in {@code @Order}.
 */
public interface AdminTodoSource {

    /** What waits now, only what this administrator may open; empty for nothing. Called on every dashboard view. */
    List<AdminTodo> waiting();
}
