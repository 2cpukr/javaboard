package com.javaboard.service.minigame.vote;

import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import com.javaboard.service.point.PointSettings;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/** The daily vote's points, each at most once a day and member ({@link PointReason#DAILY_VOTE}); none while points are off. */
@Component
class DailyVotePoints {

    private final DailyVoteSettings settings;
    private final PointSettings pointSettings;
    private final PointLedger ledger;

    DailyVotePoints(DailyVoteSettings settings, PointSettings pointSettings, PointLedger ledger) {
        this.settings = settings;
        this.pointSettings = pointSettings;
        this.ledger = ledger;
    }

    /** What voting gives now; 0 while points are off. */
    int forVoting() {
        return pointSettings.enabled() ? settings.votePoints() : 0;
    }

    int forPicked() {
        return pointSettings.enabled() ? settings.pickPoints() : 0;
    }

    /** What each of the first recommenders gets; 0 when none of them gets any. */
    int forRecommending() {
        return pointSettings.enabled() && settings.recommenders() > 0 ? settings.recommendPoints() : 0;
    }

    void voted(LocalDate day, Long userId) {
        give(userId, forVoting(), day + ":vote", "오늘의 한 표 투표");
    }

    void picked(LocalDate day, Long authorId, List<Long> recommenders) {
        give(authorId, forPicked(), day + ":pick", "오늘의 한 표 후보가 걸림");
        // In id order, as every change to several members' points locks them.
        recommenders.stream().sorted()
                .forEach(user -> give(user, forRecommending(), day + ":recommend", "오늘의 한 표 추천한 후보가 걸림"));
    }

    private void give(Long userId, int points, String refId, String description) {
        ledger.apply(new PointChange(userId, PointEntryType.EARN, points, PointReason.DAILY_VOTE, refId, null, description,
                true, false));
    }
}
