package com.javaboard.service.editor.parts;

import com.javaboard.dto.board.VideoLink;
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
 * A TikTok video, kept only as its number and played in TikTok's own player. The short address TikTok's phone app
 * shares is turned into the number while writing ({@code TiktokShortLinks}).
 */
@Component
@Order(62)
public class TiktokNode implements DocumentNode {

    private static final Pattern VIDEO_ID = Pattern.compile("^\\d{1,25}$");
    private static final EditorFeature FEATURE = new EditorFeature("tiktok", "틱톡 동영상",
            "틱톡 주소(휴대폰에서 공유한 짧은 주소 포함)에서 영상 번호만 꺼내 틱톡 플레이어로 표시",
            "<iframe src=\"" + VideoLink.tiktokPlayer("영상번호") + "\" sandbox>");

    @Override
    public String type() {
        return "tiktok";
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
        VideoFrame.render(html, "editor-tiktok", VideoLink.tiktokPlayer(attrs.get("videoId").stringValue()), "TikTok 동영상", 320, 569);
    }
}
