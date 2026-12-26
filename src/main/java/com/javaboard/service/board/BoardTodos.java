package com.javaboard.service.board;

import com.javaboard.repository.common.EntityChanges;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.common.KeptValue;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * How much waits on the boards the viewer manages, shown next to each board's name in the menu
 * ({@code fragments/sidebar-parts.html}): every feature's work ({@link BoardTodoSource}) added up. The numbers are the
 * same for every manager, so they are kept in server memory for {@code javaboard.board.todo-cache-ttl} (30 s) and
 * counted again as soon as this server changes one ({@link #changed}); another server shows it within that time. Who
 * manages no board costs no query.
 */
@Component("boardTodos")
public class BoardTodos {

    private final List<BoardTodoSource> sources;
    private final BoardAccess access;
    private final KeptValue<Map<Long, Long>> kept;

    public BoardTodos(List<BoardTodoSource> sources, BoardAccess access,
                      @Value("${javaboard.board.todo-cache-ttl:30s}") Duration ttl) {
        this.sources = List.copyOf(sources);
        this.access = access;
        this.kept = new KeptValue<>(ttl);
    }

    /**
     * What waits on the boards the viewer manages, by board code; boards where nothing waits are left out. The map may
     * be asked for {@code null} (a menu entry that is no board).
     */
    public Map<String, Long> mine() {
        var viewer = SecurityContextHolder.getContext().getAuthentication();
        if (viewer == null || !(viewer.getPrincipal() instanceof DatabaseUserPrincipal)) {
            return Collections.emptyMap();
        }
        var managed = access.managed(viewer);
        if (managed.isEmpty()) {
            return Collections.emptyMap();
        }
        var waiting = kept.get(this::count);
        var mine = new HashMap<String, Long>();
        managed.stream().flatMap(group -> group.boards().stream()).forEach(board -> {
            long here = waiting.getOrDefault(board.id(), 0L);
            if (here > 0) {
                mine.put(board.code(), here);
            }
        });
        return mine;
    }

    /** Something came in or was done: counted again from now on, and once more when the caller's transaction ends. */
    public void changed() {
        forget();
        EntityChanges.afterTransaction(this::forget);
    }

    private void forget() {
        sources.forEach(BoardTodoSource::forget);
        kept.clear();
    }

    private Map<Long, Long> count() {
        var waiting = new HashMap<Long, Long>();
        sources.forEach(source -> source.waitingByBoard().forEach((board, count) -> waiting.merge(board, count, Long::sum)));
        return waiting;
    }
}
