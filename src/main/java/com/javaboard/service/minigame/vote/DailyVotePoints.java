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

    /** How much more the member gets who also put up the photo. */
    int forPhoto() {
        return pointSettings.enabled() ? Math.max(0, settings.photoPoints() - settings.pickPoints()) : 0;
    }

    /** What each of the first recommenders gets; 0 when none of them gets any. */
    int forRecommending() {
        return pointSettings.enabled() && settings.recommenders() > 0 ? settings.recommendPoints() : 0;
    }

    /** What each of the later recommenders gets. */
    int forLateRecommending() {
        return pointSettings.enabled() ? settings.othersPoints() : 0;
    }

    /** What a member pays to report a candidate. */
    int forReporting() {
        return pointSettings.enabled() ? settings.reportPoints() : 0;
    }

    void voted(LocalDate day, Long userId) {
        give(userId, forVoting(), day + ":vote", "A vs B 투표");
    }

    /** {@code withPhoto}: the member put up the photo too; {@code recommenders}: all of them, first come first. */
    void picked(LocalDate day, Long authorId, boolean withPhoto, List<Long> recommenders) {
        var changes = new ArrayList<PointChange>();
        changes.add(picked(authorId, forPicked(), day + ":pick", "A vs B에 올린 vs가 걸림"));
        if (withPhoto) {
            changes.add(picked(authorId, forPhoto(), day + ":photo", "A vs B에 올린 vs의 사진"));
        }
        int first = Math.min(settings.recommenders(), recommenders.size());
        for (int i = 0; i < recommenders.size(); i++) {
            changes.add(picked(recommenders.get(i), i < first ? forRecommending() : forLateRecommending(), day + ":recommend",
                    "A vs B에서 추천한 vs가 걸림"));
        }
        // All in a few queries; a day is hung once, so nobody is paid twice.
        ledger.applyAll(changes);
    }

    private static PointChange picked(Long userId, int points, String refId, String description) {
        return new PointChange(userId, PointEntryType.EARN, points, PointReason.DAILY_VOTE, refId, null, description, false, false);
    }

    /** Only the photo of the vote hung on {@code hungOn} is taken down. */
    void photoTakenDown(LocalDate hungOn, Long authorId) {
        ledger.takeBack(authorId, PointReason.DAILY_VOTE, hungOn + ":photo", null);
    }

    /** 403 when the member has too few points. */
    void reported(Long candidateId, Long userId) {
        ledger.apply(new PointChange(userId, PointEntryType.USE, -forReporting(), PointReason.DAILY_VOTE,
                reportRef(candidateId), null, "A vs B 신고", true, true));
    }

    /** The candidate is taken down: {@code hungOn} is the day it is the vote of, null while it waited. */
    void takenDown(Long candidateId, LocalDate hungOn, Long authorId, List<Long> recommenders, List<Long> reporters) {
        var refs = new TreeMap<Long, List<String>>();
        if (hungOn != null) {
            refs.computeIfAbsent(authorId, id -> new ArrayList<>()).addAll(List.of(hungOn + ":pick", hungOn + ":photo"));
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
