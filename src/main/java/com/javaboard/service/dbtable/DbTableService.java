package com.javaboard.service.dbtable;

import com.javaboard.dto.dbtable.DbTableListView;
import com.javaboard.dto.dbtable.DbTableRow;
import com.javaboard.dto.dbtable.DbTableView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.common.ByteSizes;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The DB table screens (menu {@value #MENU}, super administrators only): how large every table is and what fields and
 * indexes it has. Only {@link TableCatalog} is asked, so nothing kept in a table can be seen here, and nothing changed.
 */
@Service
public class DbTableService {

    public static final String MENU = "db-tables";
    private static final String NUMBERED = "자동 번호";

    private final TableCatalog catalog;
    private final Map<String, String> descriptions = new HashMap<>();

    public DbTableService(TableCatalog catalog, List<TableDescriptions> described) {
        this.catalog = catalog;
        described.forEach(source -> descriptions.putAll(source.descriptions()));
    }

    /** The tables whose name or description contains {@code query} (all when blank), the largest first. */
    @Transactional(readOnly = true)
    public DbTableListView tables(String query) {
        var text = query.strip();
        if (!catalog.available()) {
            return new DbTableListView(false, text, null, 0, null, List.of());
        }
        var all = catalog.tables();
        var wanted = text.toLowerCase(Locale.ROOT);
        var found = all.stream().map(table -> Map.entry(table, row(table)))
                .filter(entry -> entry.getValue().name().toLowerCase(Locale.ROOT).contains(wanted)
                        || entry.getValue().description().toLowerCase(Locale.ROOT).contains(wanted))
                .sorted(Comparator.comparingLong((Map.Entry<TableCatalog.Table, DbTableRow> entry) ->
                        entry.getKey().totalBytes()).reversed().thenComparing(entry -> entry.getKey().name()))
                .map(Map.Entry::getValue).toList();
        return new DbTableListView(true, text, ByteSizes.format(catalog.databaseBytes()), all.size(),
                ByteSizes.format(all.stream().mapToLong(TableCatalog.Table::indexBytes).sum()), found);
    }

    /** One table of the catalog; 404 for any other name, a partition's included. */
    @Transactional(readOnly = true)
    public DbTableView table(String name) {
        var tables = catalog.available() ? catalog.tables() : List.<TableCatalog.Table>of();
        var table = tables.stream().filter(candidate -> candidate.name().equals(name)).findFirst()
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "테이블을 찾을 수 없습니다."));
        return new DbTableView(row(table),
                catalog.fields(table.name()).stream().map(DbTableService::field).toList(),
                catalog.indexes(table.name()).stream().map(DbTableService::index).toList());
    }

    private DbTableRow row(TableCatalog.Table table) {
        var partitions = table.partitions() == 0 ? null
                : (table.byList() ? "게시판별 " : "월별 ") + table.partitions() + "개";
        return new DbTableRow(table.name(), descriptions.getOrDefault(table.name(), ""), partitions, table.rowEstimate(),
                ByteSizes.format(table.dataBytes()), ByteSizes.format(table.indexBytes()),
                ByteSizes.format(table.totalBytes()));
    }

    private static DbTableView.Field field(TableCatalog.Field field) {
        var type = field.type().replace("character varying", "varchar").replace(" without time zone", "");
        return new DbTableView.Field(field.name(), type, field.required(), defaultValue(field));
    }

    private static String defaultValue(TableCatalog.Field field) {
        var value = field.defaultValue();
        if (field.numbered() || value != null && value.startsWith("nextval(")) {
            return NUMBERED;
        }
        // 'basic'::character varying → 'basic'
        return value == null ? "" : value.replaceFirst("::[a-z ]+(\\(\\d+\\))?$", "");
    }

    private static DbTableView.Index index(TableCatalog.Index index) {
        var kind = index.primary() ? "기본 키" : index.unique() ? "중복 불가" : "";
        return new DbTableView.Index(index.name(), index.fields(), kind, ByteSizes.format(index.bytes()));
    }
}
