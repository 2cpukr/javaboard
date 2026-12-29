package com.javaboard.service.editor.parts;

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

/**
 * The editor's plain parts: always-kept structure (paragraph text's line break, list items) and the marks and blocks
 * that are one tag each. The order is the order of the administrator's list.
 */
@Configuration(proxyBeanMethods = false)
public class BasicParts {

    public static final String BLOCKQUOTE = "blockquote";
    public static final String CODE_BLOCK = "codeBlock";

    @Bean
    @Order(10)
    DocumentMark bold() {
        return new SimpleMark("bold", new EditorFeature("bold", "굵게", "글자를 굵게", "<strong>"), "strong");
    }

    @Bean
    @Order(11)
    DocumentMark italic() {
        return new SimpleMark("italic", new EditorFeature("italic", "기울임", "글자를 기울임꼴로", "<em>"), "em");
    }

    @Bean
    @Order(12)
    DocumentMark underline() {
        return new SimpleMark("underline", new EditorFeature("underline", "밑줄", "글자에 밑줄", "<u>"), "u");
    }

    @Bean
    @Order(13)
    DocumentMark strike() {
        return new SimpleMark("strike", new EditorFeature("strike", "취소선", "글자에 가운데 줄", "<s>"), "s");
    }

    @Bean
    @Order(14)
    DocumentMark code() {
        return new SimpleMark("code", new EditorFeature("code", "코드(글자)", "문장 안의 짧은 코드", "<code>"), "code");
    }

    @Bean
    @Order(30)
    DocumentNode bulletList() {
        return new SimpleNode("bulletList", new EditorFeature("bulletList", "글머리 목록", "• 표시 목록", "<ul><li>"),
                "ul", Integer.MAX_VALUE, ListItems.TYPE);
    }

    @Bean
    @Order(32)
    DocumentNode listItem() {
        return SimpleNode.part(ListItems.TYPE, Content.BLOCKS, "li");
    }

    @Bean
    @Order(33)
    DocumentNode blockquote() {
        return new SimpleNode(BLOCKQUOTE, new EditorFeature("blockquote", "인용", "인용한 글 묶음", "<blockquote>"),
                Content.BLOCKS, "blockquote");
    }

    @Bean
    @Order(35)
    DocumentNode horizontalRule() {
        return new SimpleNode("horizontalRule", new EditorFeature("horizontalRule", "구분선", "가로 줄", "<hr>"),
                Content.NONE, "hr");
    }

    @Bean
    @Order(2)
    DocumentNode hardBreak() {
        return new SimpleNode("hardBreak", null, Content.NONE, "br") {
            @Override
            public boolean inline() {
                return true;
            }

            @Override
            public String plainText(JsonNode attrs) {
                return "\n";
            }
        };
    }

    @Bean
    @Order(34)
    DocumentNode codeBlock() {
        return new SimpleNode(CODE_BLOCK, new EditorFeature(CODE_BLOCK, "코드 블록", "여러 줄 코드(서식 없음)", "<pre><code>"),
                Content.INLINE, "pre") {
            @Override
            public boolean keepsMarks() {
                return false;
            }

            @Override
            public void render(JsonNode attrs, Html html, Runnable children, RenderContext context) {
                html.open("pre").open("code");
                children.run();
                html.close("code").close("pre");
            }
        };
    }
}
