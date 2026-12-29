package com.javaboard.service.minigame.commentbot;

import com.javaboard.service.point.policy.PointPolicySection;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** The comment bot's points on the point policy page, while it is on. */
@Component
public class CommentBotPointPolicy implements PointPolicySection {

    private final CommentBotSettings settings;

    public CommentBotPointPolicy(CommentBotSettings settings) {
        this.settings = settings;
    }

    @Override
    public int order() {
        return 41;
    }

    @Override
    public Optional<Section> section(Authentication viewer) {
        if (!settings.enabled()) {
            return Optional.empty();
        }
        return Optional.of(Section.of("minigame-comment-bot", "미니 게임: 댓글 봇", settings.rules()));
    }
}
