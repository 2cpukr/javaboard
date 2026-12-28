package com.javaboard.service.minigame.vote;

import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import com.javaboard.service.point.PointSettings;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * The daily vote's points ({@link PointReason#DAILY_VOTE}), none while points are off: what is given at most once a day
 * and member, and what a report costs, so that nobody reports for nothing. When reports take a candidate down, its
 * reporters get theirs back, and what was given for it on the day it was hung is taken back.
 */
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

    /** What a member pays to report a candidate. */
    int forReporting() {
        return pointSettings.enabled() ? settings.reportPoints() : 0;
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

    /** 403 when the member has too few points. */
    void reported(Long candidateId, Long userId) {
        ledger.apply(new PointChange(userId, PointEntryType.USE, -forReporting(), PointReason.DAILY_VOTE,
                reportRef(candidateId), null, "오늘의 한 표 신고", true, true));
    }

    /** The candidate is taken down: {@code hungOn} is the day it is the vote of, null while it waited. */
    void takenDown(Long candidateId, LocalDate hungOn, Long authorId, List<Long> recommenders, List<Long> reporters) {
        var refs = new TreeMap<Long, List<String>>();
        if (hungOn != null) {
            refs.computeIfAbsent(authorId, id -> new ArrayList<>()).add(hungOn + ":pick");
            recommenders.forEach(user -> refs.computeIfAbsent(user, id -> new ArrayList<>()).add(hungOn + ":recommend"));
        }
        reporters.forEach(user -> refs.computeIfAbsent(user, id -> new ArrayList<>()).add(reportRef(candidateId)));
        // In id order, as in picked. What a member did not get or pay changes nothing.
        refs.forEach((user, targets) -> targets.forEach(ref -> ledger.takeBack(user, PointReason.DAILY_VOTE, ref, null)));
    }

    private static String reportRef(Long candidateId) {
        return "report:" + candidateId;
    }

    private void give(Long userId, int points, String refId, String description) {
        ledger.apply(new PointChange(userId, PointEntryType.EARN, points, PointReason.DAILY_VOTE, refId, null, description,
                true, false));
    }
}
