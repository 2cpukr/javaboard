package com.javaboard.service.partition;

import com.javaboard.service.board.BoardCreatedEvent;
import com.javaboard.service.board.BoardDeletingEvent;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

import static com.javaboard.service.partition.PartitionedTables.quote;

/**
 * One partition per board in every table partitioned by board (V26: posts, comments, votes, attachments), made in
 * the transaction that makes the board and dropped in the one that deletes it (boards with posts are never deleted,
 * so the partitions are empty then). At startup the partitions of existing boards are checked.
 */
@Component
public class BoardPartitions {

    private final PartitionedTables tables;
    private final JdbcTemplate jdbc;

    public BoardPartitions(PartitionedTables tables, JdbcTemplate jdbc) {
        this.tables = tables;
        this.jdbc = jdbc;
    }

    @EventListener
    public void onBoardCreated(BoardCreatedEvent event) {
        create(tables.byBoard(), event.boardId());
    }

    @EventListener
    public void onBoardDeleting(BoardDeletingEvent event) {
        var existing = tables.byBoard().stream()
                .filter(table -> tables.exists(table.boardPartition(event.boardId()))).toList();
        // Detached first, so no partition is dropped while another one's foreign keys still point at it.
        for (var table : existing) {
            tables.execute("ALTER TABLE " + quote(table.name()) + " DETACH PARTITION "
                    + quote(table.boardPartition(event.boardId())));
        }
        for (var table : existing) {
            tables.execute("DROP TABLE " + quote(table.boardPartition(event.boardId())));
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void checkExistingBoards() {
        var byBoard = tables.byBoard();
        if (!byBoard.isEmpty()) {
            // The partitioned tables are read once, not again for every board.
            jdbc.queryForList("SELECT id FROM boards", Long.class).forEach(id -> create(byBoard, id));
        }
    }

    private void create(List<PartitionedTable> byBoard, long boardId) {
        for (var table : byBoard) {
            tables.execute("CREATE TABLE IF NOT EXISTS " + quote(table.boardPartition(boardId)) + " PARTITION OF "
                    + quote(table.name()) + " FOR VALUES IN (" + boardId + ")");
        }
    }
}
