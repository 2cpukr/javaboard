package com.javaboard.service.editor.parts;

import com.javaboard.service.editor.DocumentCheck;
import com.javaboard.service.editor.DocumentMark;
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

import java.util.Optional;

/**
 * Highlighted text, check lists and folds (Tiptap's highlight, task list and details extensions). A check list's
 * boxes are shown, not clicked, on the page; a fold is closed on the page until a reader opens it.
 */
@Configuration(proxyBeanMethods = false)
public class ExtraParts {

    private static final String TASK_ITEM = "taskItem";
    private static final String SUMMARY = "detailsSummary";
    private static final String DETAILS_CONTENT = "detailsContent";

    @Bean
    @Order(15)
    DocumentMark highlight() {
        return new SimpleMark("highlight", new EditorFeature("highlight", "형광펜", "글자에 노란 바탕", "<mark>"), "mark");
    }

    @Bean
    @Order(31)
    DocumentNode taskList() {
        return new SimpleNode("taskList", new EditorFeature("taskList", "체크 목록", "☑ 표시 목록(글 화면에서는 보기만)",
                "<ul><li>"), "ul", Integer.MAX_VALUE, TASK_ITEM) {
            @Override
            public void render(JsonNode attrs, Html html, Runnable children, RenderContext context) {
                html.open("ul", "class", "rich-tasks");
                children.run();
                html.close("ul");
            }
        };
    }

    @Bean
    @Order(32)
    DocumentNode taskItem() {
        return new SimpleNode(TASK_ITEM, null, Content.BLOCKS, "li") {
            @Override
            public boolean standalone() {
                return false;
            }

            @Override
            public Optional<ObjectNode> attrs(JsonNode attrs, DocumentCheck check) {
                var out = check.newObject();
                var checked = attrs == null ? null : attrs.get("checked");
                out.put("checked", checked != null && checked.isBoolean() && checked.booleanValue());
                return Optional.of(out);
            }

            @Override
            public void render(JsonNode attrs, Html html, Runnable children, RenderContext context) {
                boolean done = attrs.path("checked").asBoolean(false);
                html.open("li", "class", done ? "rich-task done" : "rich-task")
                        .open("span", "class", "rich-check", "aria-hidden", "true").close("span")
                        .open("span", "class", "sr-only").text(done ? "완료: " : "할 일: ").close("span")
                        .open("div");
                children.run();
                html.close("div").close("li");
            }
        };
    }

    @Bean
    @Order(37)
    DocumentNode details() {
        return new SimpleNode("details", new EditorFeature("details", "접기", "누르면 펼쳐지는 칸(스포일러, 긴 내용)",
                "<details><summary>"), "details", 2, DETAILS_CONTENT, SUMMARY) {
            @Override
            public void render(JsonNode attrs, Html html, Runnable children, RenderContext context) {
                html.open("details", "class", "rich-details");
                children.run();
                html.close("details");
            }
        };
    }

    @Bean
    @Order(38)
    DocumentNode detailsSummary() {
        return SimpleNode.part(SUMMARY, Content.INLINE, "summary");
    }

    @Bean
    @Order(38)
    DocumentNode detailsContent() {
        return SimpleNode.part(DETAILS_CONTENT, Content.BLOCKS, "div");
    }
}
