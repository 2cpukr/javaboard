package com.javaboard.service.admin.dashboard;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** The dashboard's 할 일 line: what every {@link AdminTodoSource} has waiting for the signed-in administrator. */
@Service
public class AdminTodos {

    private final List<AdminTodoSource> sources;

    public AdminTodos(List<AdminTodoSource> sources) {
        this.sources = sources;
    }

    @Transactional(readOnly = true)
    public List<AdminTodo> now() {
        return sources.stream().flatMap(source -> source.waiting().stream()).filter(todo -> todo.count() > 0).toList();
    }
}
