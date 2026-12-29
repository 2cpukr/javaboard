package com.javaboard.service.minigame.commentbot;

import com.javaboard.service.board.comment.SiteCommentWriter;
import com.javaboard.service.point.PointSettings;
import org.springframework.stereotype.Component;

import java.util.List;

/** The comment bot as the writer of its comments: its name, and how it works for whoever presses the name. */
@Component
public class CommentBotWriter implements SiteCommentWriter {

    private final CommentBotSettings settings;
    private final PointSettings points;

    public CommentBotWriter(CommentBotSettings settings, PointSettings points) {
        this.settings = settings;
        this.points = points;
    }

    @Override
    public String key() {
        return CommentBot.GAME;
    }

    @Override
    public String name() {
        return settings.name();
    }

    @Override
    public List<String> rules() {
        return settings.enabled() && points.enabled() ? settings.rules()
                : List.of("사람이 아니라 사이트의 자동 댓글입니다.", "지금은 쉬고 있어 새 댓글을 달지 않습니다.");
    }
}
