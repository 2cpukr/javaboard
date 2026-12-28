package com.javaboard.service.minigame.vote;

import com.javaboard.service.point.policy.PointPolicySection;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/** The daily vote's points on the point policy page, while it is on. */
@Component
public class DailyVotePointPolicy implements PointPolicySection {

    private final DailyVoteGame game;
    private final DailyVoteQueryService query;

    public DailyVotePointPolicy(DailyVoteGame game, DailyVoteQueryService query) {
        this.game = game;
        this.query = query;
    }

    @Override
    public int order() {
        return 31;
    }

    @Override
    public Optional<Section> section(Authentication viewer) {
        return game.enabled() ? Optional.of(new Section("daily-vote", DailyVoteGame.NAME, query.rules(), List.of(),
                DailyVoteGame.PATH, "오늘의 한 표 하기")) : Optional.empty();
    }
}
