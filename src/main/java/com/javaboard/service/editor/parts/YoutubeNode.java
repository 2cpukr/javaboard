package com.javaboard.service.editor.parts;

import com.javaboard.service.editor.DocumentCheck;
import com.javaboard.service.editor.DocumentNode;
import com.javaboard.service.editor.EditorFeature;
import com.javaboard.service.editor.Html;
import com.javaboard.service.editor.RenderContext;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A YouTube video, kept only as its 11-character id. The site writes the player itself: the privacy-enhanced
 * {@code www.youtube-nocookie.com} embed in a sandboxed frame; any other frame or address is never kept.
 */
@Component
@Order(61)
public class YoutubeNode implements DocumentNode {

    public static final String EMBED_ORIGIN = "https://www.youtube-nocookie.com";
    private static final Pattern VIDEO_ID = Pattern.compile("^[A-Za-z0-9_-]{11}$");
    private static final EditorFeature FEATURE = new EditorFeature("youtube", "유튜브 동영상",
            "유튜브 주소에서 영상 번호(11자)만 꺼내 유튜브 쿠키 없는 플레이어로 표시",
            "<iframe src=\"" + EMBED_ORIGIN + "/embed/영상번호\" sandbox>");

    @Override
    public String type() {
        return "youtube";
    }

    @Override
    public Optional<EditorFeature> feature() {
        return Optional.of(FEATURE);
    }

    @Override
    public Content content() {
        return Content.NONE;
    }

    @Override
    public Optional<ObjectNode> attrs(JsonNode attrs, DocumentCheck check) {
        var id = attrs == null ? null : attrs.get("videoId");
        if (id == null || !id.isString() || !VIDEO_ID.matcher(id.stringValue()).matches()) {
            return Optional.empty();
        }
        var out = check.newObject();
        out.put("videoId", id.stringValue());
        return Optional.of(out);
    }

    @Override
    public String plainText(JsonNode attrs) {
        return "[동영상]";
    }

    @Override
    public void render(JsonNode attrs, Html html, Runnable children, RenderContext context) {
        VideoFrame.render(html, "editor-youtube", EMBED_ORIGIN + "/embed/" + attrs.get("videoId").stringValue(),
                "YouTube 동영상", 560, 315);
    }
}
