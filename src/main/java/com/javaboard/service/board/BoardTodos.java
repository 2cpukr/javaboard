package com.javaboard.service.board;

import com.javaboard.repository.board.BoardEntry;
import com.javaboard.repository.common.EntityChanges;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.common.KeptValue;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What waits on the boards the viewer manages, listed under 할 일 at the top of the menu
 * ({@code fragments/sidebar-parts.html}): a line per board and kind of work ({@link BoardTodoSource}). The numbers are the
 * same for every manager, so they are kept in server memory for {@code javaboard.board.todo-cache-ttl} (30 s) and
 * counted again as soon as this server changes one ({@link #changed}); another server shows it within that time. Who
 * manages no board costs no query.
 */
@Component("boardTodos")
public class BoardTodos {

    private final List<BoardTodoSource> sources;
    private final BoardAccess access;
    private final BoardDirectory directory;
    private final KeptValue<Map<BoardTodoSource, Map<Long, Long>>> kept;

    public BoardTodos(List<BoardTodoSource> sources, BoardAccess access, BoardDirectory directory,
                      @Value("${javaboard.board.todo-cache-ttl:30s}") Duration ttl) {
        this.sources = List.copyOf(sources);
        this.access = access;
        this.directory = directory;
        this.kept = new KeptValue<>(ttl);
    }

    /** What waits on the boards the viewer manages, in the order of the boards; where nothing waits there is no line. */
    public List<BoardTodo> mine() {
        var viewer = SecurityContextHolder.getContext().getAuthentication();
        if (viewer == null || !(viewer.getPrincipal() instanceof DatabaseUserPrincipal)) {
            return List.of();
        }
        var managed = access.managed(viewer);
        if (managed.isEmpty()) {
            return List.of();
        }
        var waiting = kept.get(this::count);
        return managed.stream().flatMap(group -> group.boards().stream())
                .flatMap(item -> directory.byId(item.id()).stream())
                .flatMap(board -> sources.stream().flatMap(source -> line(source, board, waiting.get(source)))).toList();
    }

    private static Stream<BoardTodo> line(BoardTodoSource source, BoardEntry board, Map<Long, Long> waiting) {
        long here = waiting.getOrDefault(board.id(), 0L);
        // The numbers may be older than the board's skin: where the kind of work is gone there is no page to open.
        var page = here > 0 ? source.handledAt(board) : null;
        return page == null ? Stream.empty() : Stream.of(new BoardTodo(board.name(), source.kind(), here, page));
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

    private Map<BoardTodoSource, Map<Long, Long>> count() {
        return sources.stream().collect(Collectors.toMap(Function.identity(), BoardTodoSource::waitingByBoard));
    }
}
