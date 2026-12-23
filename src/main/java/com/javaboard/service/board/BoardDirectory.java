package com.javaboard.service.board;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.BoardGroup;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.repository.board.BoardRepository;
import com.javaboard.repository.common.EntityChanges;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Every board's id, code, name and group ({@link BoardEntry}) in display order, kept in server memory for
 * {@code javaboard.board.settings-cache-ttl} (60 s; 0: read every time). Each page asks it several times (the sidebar
 * menu, the boards one may read, the group a board's permissions follow), which took 3~5 queries per request. A board
 * or group saved through JPA drops the copy at once and again when its transaction ends ({@link EntityChanges}), so on
 * one server the time only bounds how long a change made directly in the database goes unseen; another server keeps its
 * copy until the time runs out.
 * <p>
 * A board opened with its settings ({@link #withSettings}) is kept the same way, one by one.
 */
@Component
public class BoardDirectory {

    private record Snapshot(List<BoardEntry> boards, Map<Long, BoardEntry> byId, Map<String, BoardEntry> byCode,
                            Instant until) {
    }

    private final BoardRepository boards;
    private final Duration ttl;
    /** Counts changes, so a copy read while a change was being saved is not kept. */
    private final AtomicLong changes = new AtomicLong();
    private volatile Snapshot kept;
    private final Map<String, Opened> opened = new ConcurrentHashMap<>();

    /** A board with all its settings and its group. */
    private record Opened(Board board, Instant until) {
    }

    public BoardDirectory(BoardRepository boards, EntityChanges entityChanges,
                          @Value("${javaboard.board.settings-cache-ttl:60s}") Duration ttl) {
        this.boards = boards;
        this.ttl = ttl;
        entityChanges.onChange(List.of(Board.class, BoardGroup.class), this::forget);
    }

    /** Every board, open or not, in display order. */
    public List<BoardEntry> all() {
        return snapshot().boards();
    }

    /** The board with this id, open or not. */
    public Optional<BoardEntry> byId(Long id) {
        return Optional.ofNullable(snapshot().byId().get(id));
    }

    /** The board with this code, open or not. */
    public Optional<BoardEntry> byCode(String code) {
        return Optional.ofNullable(snapshot().byCode().get(code));
    }

    /**
     * The board with this code with all its settings and its group, open or not. Every request shares the one kept: it is
     * for reading only (whoever changes a board loads it by its id in their own transaction).
     */
    public Optional<Board> withSettings(String code) {
        var now = Instant.now();
        var current = opened.get(code);
        if (current != null && now.isBefore(current.until())) {
            return Optional.of(current.board());
        }
        var before = changes.get();
        var read = boards.findByCode(code);
        read.ifPresent(board -> keep(before, () -> opened.put(code, new Opened(board, now.plus(ttl)))));
        return read;
    }

    /** Every board's name with its group's, e.g. {@code 커뮤니티 › 자유게시판}, by id in display order. */
    public Map<Long, String> labels() {
        var labels = new LinkedHashMap<Long, String>();
        all().forEach(board -> labels.put(board.id(), board.groupName() + " › " + board.name()));
        return labels;
    }

    /** Drops the kept copy, so the next call reads the database again. */
    public synchronized void forget() {
        changes.incrementAndGet();
        kept = null;
        opened.clear();
    }

    /** Keeps what was read when {@link #changes} stood at {@code before}, unless a board changed since. */
    private synchronized void keep(long before, Runnable store) {
        if (ttl.isPositive() && changes.get() == before) {
            store.run();
        }
    }

    private Snapshot snapshot() {
        var now = Instant.now();
        var current = kept;
        if (current != null && now.isBefore(current.until())) {
            return current;
        }
        var before = changes.get();
        var entries = List.copyOf(boards.findEntries());
        var byId = new HashMap<Long, BoardEntry>();
        var byCode = new HashMap<String, BoardEntry>();
        for (var entry : entries) {
            byId.put(entry.id(), entry);
            byCode.put(entry.code(), entry);
        }
        var read = new Snapshot(entries, Map.copyOf(byId), Map.copyOf(byCode), now.plus(ttl));
        keep(before, () -> kept = read);
        return read;
    }
}
