package com.javaboard.service.dbtable;

import com.javaboard.service.common.DatabaseProduct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * The tables of the current schema as the PostgreSQL catalog describes them: names, sizes, fields and indexes. Only the
 * catalog is read, never a table's rows, and names from requests are only ever compared with it. Partitions are counted
 * with their table. Nothing on other databases (the H2 tests).
 */
@Component
public class TableCatalog {

    private static final String TABLES = """
            SELECT root.relname AS name, p.partstrat AS strategy, COUNT(*) FILTER (WHERE c.oid <> root.oid) AS partitions,
                   SUM(c.reltuples) FILTER (WHERE c.relkind = 'r' AND c.reltuples >= 0)::bigint AS row_estimate,
                   COALESCE(SUM(pg_table_size(c.oid)), 0)::bigint AS data_bytes,
                   COALESCE(SUM(pg_indexes_size(c.oid)), 0)::bigint AS index_bytes
            FROM pg_class c
            JOIN pg_namespace n ON n.oid = c.relnamespace
            LEFT JOIN pg_inherits i ON i.inhrelid = c.oid
            JOIN pg_class root ON root.oid = COALESCE(i.inhparent, c.oid)
            LEFT JOIN pg_partitioned_table p ON p.partrelid = root.oid
            WHERE n.nspname = current_schema() AND c.relkind IN ('r', 'p')
            GROUP BY root.relname, p.partstrat""";

    private static final String FIELDS = """
            SELECT a.attname AS name, format_type(a.atttypid, a.atttypmod) AS type, a.attnotnull AS required,
                   a.attidentity <> '' AS numbered, pg_get_expr(d.adbin, d.adrelid) AS default_value
            FROM pg_attribute a
            JOIN pg_class c ON c.oid = a.attrelid
            JOIN pg_namespace n ON n.oid = c.relnamespace
            LEFT JOIN pg_attrdef d ON d.adrelid = a.attrelid AND d.adnum = a.attnum
            WHERE n.nspname = current_schema() AND c.relname = ? AND a.attnum > 0 AND NOT a.attisdropped
            ORDER BY a.attnum""";

    private static final String INDEXES = """
            SELECT ic.relname AS name, x.indisprimary AS is_primary, x.indisunique AS is_unique,
                   (SELECT string_agg(pg_get_indexdef(ic.oid, k, true), ', ' ORDER BY k)
                    FROM generate_series(1, x.indnkeyatts) k) AS fields,
                   pg_relation_size(ic.oid) + COALESCE((SELECT SUM(pg_relation_size(i.inhrelid))
                                                        FROM pg_inherits i WHERE i.inhparent = ic.oid), 0)::bigint AS bytes
            FROM pg_index x
            JOIN pg_class ic ON ic.oid = x.indexrelid
            JOIN pg_class c ON c.oid = x.indrelid
            JOIN pg_namespace n ON n.oid = c.relnamespace
            WHERE n.nspname = current_schema() AND c.relname = ?
            ORDER BY x.indisprimary DESC, ic.relname""";

    /**
     * A table with its partitions' rows and sizes.
     *
     * @param byList      whether its partitions are by list (board) and not by range (month)
     * @param rowEstimate the planner's estimate, or {@code null} while nothing of it was counted
     */
    public record Table(String name, boolean byList, int partitions, Long rowEstimate, long dataBytes, long indexBytes) {

        public long totalBytes() {
            return dataBytes + indexBytes;
        }
    }

    public record Field(String name, String type, boolean required, boolean numbered, String defaultValue) {
    }

    public record Index(String name, String fields, boolean primary, boolean unique, long bytes) {
    }

    private final JdbcTemplate jdbc;
    private final DatabaseProduct database;

    public TableCatalog(JdbcTemplate jdbc, DatabaseProduct database) {
        this.jdbc = jdbc;
        this.database = database;
    }

    /** Whether this database's catalog can be read. */
    public boolean available() {
        return database.postgres();
    }

    /** The size of the whole database on disk. */
    public long databaseBytes() {
        return jdbc.queryForObject("SELECT pg_database_size(current_database())", Long.class);
    }

    public List<Table> tables() {
        return jdbc.query(TABLES, (row, n) -> new Table(row.getString("name"), "l".equals(row.getString("strategy")),
                row.getInt("partitions"), row.getObject("row_estimate", Long.class), row.getLong("data_bytes"),
                row.getLong("index_bytes")));
    }

    public List<Field> fields(String table) {
        return jdbc.query(FIELDS, (row, n) -> new Field(row.getString("name"), row.getString("type"),
                row.getBoolean("required"), row.getBoolean("numbered"), row.getString("default_value")), table);
    }

    public List<Index> indexes(String table) {
        return jdbc.query(INDEXES, (row, n) -> new Index(row.getString("name"), row.getString("fields"),
                row.getBoolean("is_primary"), row.getBoolean("is_unique"), row.getLong("bytes")), table);
    }
}
