package com.javaboard.service.partition;

import com.javaboard.service.common.DatabaseProduct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * The partitioned tables of the current schema, read from the PostgreSQL catalog, so a table partitioned by a new
 * migration is kept up without a list in the code. Nothing on other databases (the H2 tests), which have no partitions.
 */
@Component
public class PartitionedTables {

    private static final String QUERY = """
            SELECT c.relname AS name, a.attname AS key_column, p.partstrat AS strategy
            FROM pg_partitioned_table p
            JOIN pg_class c ON c.oid = p.partrelid
            JOIN pg_namespace n ON n.oid = c.relnamespace
            JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum = p.partattrs[0]
            WHERE n.nspname = current_schema() AND NOT c.relispartition
            ORDER BY c.relname""";

    private static final String PARTITIONS = """
            SELECT c.relname AS name, c.reltuples::bigint AS row_estimate, pg_total_relation_size(c.oid) AS bytes
            FROM pg_inherits i
            JOIN pg_class c ON c.oid = i.inhrelid
            JOIN pg_class p ON p.oid = i.inhparent
            JOIN pg_namespace n ON n.oid = p.relnamespace
            WHERE n.nspname = current_schema() AND p.relname = ?
            ORDER BY c.relname""";

    /** A partition of a table: its name, the planner's row estimate (negative: not counted yet) and its size on disk. */
    public record Partition(String name, long rowEstimate, long bytes) {
    }

    private final JdbcTemplate jdbc;
    private final DatabaseProduct database;

    public PartitionedTables(JdbcTemplate jdbc, DatabaseProduct database) {
        this.jdbc = jdbc;
        this.database = database;
    }

    public List<PartitionedTable> all() {
        if (!database.postgres()) {
            return List.of();
        }
        return jdbc.query(QUERY, (row, n) -> new PartitionedTable(row.getString("name"), row.getString("key_column"),
                "l".equals(row.getString("strategy"))));
    }

    public List<PartitionedTable> byBoard() {
        return all().stream().filter(PartitionedTable::byList).toList();
    }

    public List<PartitionedTable> byMonth() {
        return all().stream().filter(table -> !table.byList()).toList();
    }

    /** The partitions of a partitioned table, by name. */
    public List<Partition> partitions(PartitionedTable table) {
        return jdbc.query(PARTITIONS, (row, n) -> new Partition(row.getString("name"), row.getLong("row_estimate"),
                row.getLong("bytes")), table.name());
    }

    /** Whether the table exists in the current schema. */
    public boolean exists(String table) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT to_regclass(?) IS NOT NULL", Boolean.class, quote(table)));
    }

    /** Runs DDL in the caller's transaction, if any. */
    public void execute(String sql) {
        jdbc.execute(sql);
    }

    /** A quoted identifier; table names come from the catalog and the code, never from requests. */
    public static String quote(String identifier) {
        return '"' + identifier.replace("\"", "\"\"") + '"';
    }
}
