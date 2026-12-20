package com.javaboard.service.minigame.commentbot;

import com.javaboard.service.point.policy.PointPolicySection;
import com.javaboard.service.point.policy.PointText;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.List;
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
        return Optional.of(Section.of("minigame-comment-bot", "미니 게임: 댓글 봇", List.of(
                "새 글을 쓰면 " + settings.percent() + "% 확률로 봇이 축하 댓글을 달고 " + PointText.plain(settings.minPoints())
                        + "~" + PointText.plain(settings.maxPoints()) + " 중 무작위로 받습니다(회원마다 하루 "
                        + settings.daily() + "번까지).",
                "봇 댓글이 달린 글은 지울 수 없습니다.")));
    }
}
