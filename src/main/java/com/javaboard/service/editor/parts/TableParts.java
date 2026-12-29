package com.javaboard.service.editor.parts;

import com.javaboard.service.editor.DocumentCheck;
import com.javaboard.service.editor.DocumentNode;
import com.javaboard.service.editor.DocumentNode.Content;
import com.javaboard.service.editor.EditorFeature;
import com.javaboard.service.editor.Html;
import com.javaboard.service.editor.RenderContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Optional;

/**
 * Tables (Tiptap's table extension): rows of cells, a cell holding blocks; a header cell is a cell of the first row
 * marked as one. Merged cells (of a pasted table) stay merged as far as the table goes ({@link TableGrid}), widths are left
 * out; at most {@value #MAX_ROWS} rows of {@value #MAX_COLUMNS} columns. The page shows a table in a box that scrolls
 * sideways when it is wider than the post.
 */
@Configuration(proxyBeanMethods = false)
public class TableParts {

    public static final int MAX_ROWS = 30;
    public static final int MAX_COLUMNS = 10;
    private static final String ROW = "tableRow";
    private static final String CELL = "tableCell";
    private static final String HEADER = "tableHeader";

    @Bean
    @Order(36)
    DocumentNode table() {
        var feature = new EditorFeature("table", "표", "줄과 칸으로 된 표(합친 칸은 붙여 넣은 표에서만, 최대 " + MAX_ROWS + "줄 "
                + MAX_COLUMNS + "칸)", "<table>");
        return new SimpleNode("table", feature, "table", Integer.MAX_VALUE, ROW) {
            @Override
            public List<ObjectNode> arranged(List<ObjectNode> rows) {
                return TableGrid.within(rows, MAX_ROWS, MAX_COLUMNS);
            }

            @Override
            public void render(JsonNode attrs, Html html, Runnable children, RenderContext context) {
                html.open("div", "class", "rich-table").open("table").open("tbody");
                children.run();
                html.close("tbody").close("table").close("div");
            }
        };
    }

    @Bean
    @Order(37)
    DocumentNode tableRow() {
        return new SimpleNode(ROW, null, Content.CHILDREN, "tr", List.of(CELL, HEADER), Integer.MAX_VALUE, false) {
            // Every place of it may be taken by merged cells from above.
            @Override
            public boolean keptEmpty() {
                return true;
            }
        };
    }

    @Bean
    @Order(38)
    DocumentNode tableCell() {
        return cell(CELL, "td");
    }

    @Bean
    @Order(39)
    DocumentNode tableHeader() {
        return cell(HEADER, "th");
    }

    private static DocumentNode cell(String type, String tag) {
        return new SimpleNode(type, null, Content.BLOCKS, tag, List.of(), Integer.MAX_VALUE, false) {
            @Override
            public Optional<ObjectNode> attrs(JsonNode attrs, DocumentCheck check) {
                return Optional.of(TableGrid.spans(attrs, check.newObject()));
            }

            @Override
            public void render(JsonNode attrs, Html html, Runnable children, RenderContext context) {
                html.open(tag, "colspan", TableGrid.written(attrs, TableGrid.COLUMNS), "rowspan", TableGrid.written(attrs, TableGrid.ROWS));
                children.run();
                html.close(tag);
            }
        };
    }
}
