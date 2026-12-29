package com.javaboard.service.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVoteCandidate;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status;
import com.javaboard.domain.minigame.vote.DailyVoteMark;
import com.javaboard.domain.minigame.vote.DailyVoteMark.Kind;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.repository.minigame.vote.DailyVoteMarkRepository;
import com.javaboard.service.member.MemberWriteGate;
import com.javaboard.service.report.KindReports;
import com.javaboard.service.report.ReportLimits;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


/**
 * Members' recommends, which decide the coming votes, and reports: enough of them close a candidate as secret without
 * an administrator, also one that is hung now ({@link DailyVoteDesk}). A report counts for
 * {@link DailyVoteSettings#reportDays} days; after that it is over, and its member does not report the same one again.
 * Who may report follows the site's report policy ({@link ReportLimits}).
 */
@Service
public class DailyVoteMarks {

    private final DailyVoteGame game;
    private final DailyVoteSettings settings;
    private final DailyVoteCandidates owners;
    private final DailyVoteWaits waits;
    private final DailyVoteCandidateRepository candidates;
    private final DailyVoteMarkRepository marks;
    private final DailyVotePicker picker;
    private final DailyVotePoints points;
    private final MemberWriteGate gate;
    private final ReportLimits reportLimits;
    private final KindReports reports;
    private final DailyVoteDesk desk;

    public DailyVoteMarks(DailyVoteGame game, DailyVoteSettings settings, DailyVoteCandidates owners, DailyVoteWaits waits,
                          DailyVoteCandidateRepository candidates, DailyVoteMarkRepository marks, DailyVotePicker picker,
                          DailyVotePoints points, MemberWriteGate gate, ReportLimits reportLimits, KindReports reports,
                          DailyVoteDesk desk) {
        this.game = game;
        this.settings = settings;
        this.owners = owners;
        this.waits = waits;
        this.candidates = candidates;
        this.marks = marks;
        this.picker = picker;
        this.points = points;
        this.gate = gate;
        this.reportLimits = reportLimits;
        this.reports = reports;
        this.desk = desk;
    }

    /** {@code seen}: how often it had been changed when the member saw it. Recommends the candidate, or takes the recommend back ({@code on} false); nothing changes when it already is so. */
    @Transactional
    public void recommend(Long userId, Long id, boolean on, int seen) {
        game.requireOn();
        gate.hold(userId);
        var candidate = candidates.findLocked(id).filter(found -> found.isWaiting() && !found.isHidden()).orElseThrow(DailyVoteCandidates::gone);
        if (candidate.getAuthorId().equals(userId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "내 후보는 추천할 수 없습니다.");
        }
        var mark = marks.findByCandidateIdAndUserIdAndKind(id, userId, Kind.RECOMMEND);
        if (mark.isPresent() == on) {
            return;
        }
        if (!on) {
            marks.delete(mark.get());
            candidate.recommended(-1);
            return;
        }
        requireSeen(candidate, seen);
        waits.requireNotNew(userId);
        int daily = settings.dailyRecommends();
        if (marks.countByUserIdAndKindAndCreatedAtGreaterThanEqual(userId, Kind.RECOMMEND, picker.startOfToday()) >= daily) {
            throw new BusinessException(HttpStatus.CONFLICT, "추천은 하루에 " + daily + "번까지 할 수 있습니다.");
        }
        marks.save(new DailyVoteMark(id, userId, Kind.RECOMMEND));
        candidate.recommended(1);
    }

    /** Reports the candidate; the last report needed closes it, which nobody is told. */
    @Transactional
    public void report(Long userId, Long id, int seen) {
        game.requireOn();
        gate.hold(userId);
        var candidate = reportable(userId, id);
        requireSeen(candidate, seen);
        if (reports.reported(ReportTarget.VOTE, id, userId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "이미 신고했습니다.");
        }
        waits.requireNotNew(userId);
        reportLimits.require(userId, candidate.getAuthorId());
        candidate.reported();
        points.reported(id, userId);
        reports.add(ReportTarget.VOTE, id, candidate.getAuthorId(), candidate.getChoiceA() + " vs " + candidate.getChoiceB(), userId);
        if (owners.reportersOf(id).size() >= settings.reports()) {
            desk.closeByReports(candidate);
        }
    }

    /** 409 when its member changed it since: what was pressed was meant for the older one. */
    private static void requireSeen(DailyVoteCandidate candidate, int seen) {
        if (candidate.isWaiting() && candidate.getEdits() != seen) {
            throw new BusinessException(HttpStatus.CONFLICT, "그사이 내용이 바뀌었습니다. 다시 보고 눌러 주세요.");
        }
    }

    /** One that waits or hangs now and is not closed; past votes are over. */
    private DailyVoteCandidate reportable(Long userId, Long id) {
        var candidate = candidates.findLocked(id).filter(found -> !found.isHidden() && (found.isWaiting() || picker.isHung(id)))
                .orElseThrow(DailyVoteCandidates::gone);
        if (candidate.getAuthorId().equals(userId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "내 후보는 신고할 수 없습니다.");
        }
        return candidate;
    }
}
