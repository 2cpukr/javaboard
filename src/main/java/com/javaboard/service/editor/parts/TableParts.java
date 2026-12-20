package com.javaboard.service.editor.parts;

import com.javaboard.service.editor.DocumentNode;
import com.javaboard.service.editor.DocumentNode.Content;
import com.javaboard.service.editor.EditorFeature;
import com.javaboard.service.editor.Html;
import com.javaboard.service.editor.RenderContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import tools.jackson.databind.JsonNode;

/**
 * Tables (Tiptap's table extension): rows of cells, a cell holding blocks; a header cell is a cell of the first row
 * marked as one. No merged cells and no widths (their attributes are left out), at most {@value #MAX_ROWS} rows of
 * {@value #MAX_COLUMNS} cells. The page shows a table in a box that scrolls sideways when it is wider than the post.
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
        var feature = new EditorFeature("table", "표", "줄과 칸으로 된 표(칸 합치기 없음, 최대 " + MAX_ROWS + "줄 "
                + MAX_COLUMNS + "칸)", "<table>");
        return new SimpleNode("table", feature, "table", MAX_ROWS, ROW) {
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
        return SimpleNode.part(ROW, "tr", MAX_COLUMNS, CELL, HEADER);
    }

    @Bean
    @Order(38)
    DocumentNode tableCell() {
        return SimpleNode.part(CELL, Content.BLOCKS, "td");
    }

    @Bean
    @Order(39)
    DocumentNode tableHeader() {
        return SimpleNode.part(HEADER, Content.BLOCKS, "th");
    }
}
