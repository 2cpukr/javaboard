package com.javaboard.service.minigame.vote;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.minigame.vote.DailyVote;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status;
import com.javaboard.domain.minigame.vote.DailyVoteMark;
import com.javaboard.domain.minigame.vote.DailyVoteMark.Kind;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.repository.minigame.vote.DailyVoteMarkRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberWriteGate;
import com.javaboard.service.report.KindReports;
import com.javaboard.service.report.ReportLimits;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Members' recommends, which decide the coming votes, and reports: enough of them take a candidate down without an
 * administrator, also one that is hung now. A report counts for
 * {@link DailyVoteSettings#reportDays} days; after that it is over, and its member does not report the same one again.
 * Who may report follows the site's report policy ({@link ReportLimits}).
 */
@Service
public class DailyVoteMarks {

    private final DailyVoteGame game;
    private final DailyVoteSettings settings;
    private final DailyVoteCandidates owners;
    private final DailyVoteCandidateRepository candidates;
    private final DailyVoteMarkRepository marks;
    private final DailyVotePicker picker;
    private final DailyVotePoints points;
    private final MemberWriteGate gate;
    private final ReportLimits reportLimits;
    private final KindReports reports;
    private final AuditRecorder auditRecorder;

    public DailyVoteMarks(DailyVoteGame game, DailyVoteSettings settings, DailyVoteCandidates owners,
                          DailyVoteCandidateRepository candidates, DailyVoteMarkRepository marks, DailyVotePicker picker,
                          DailyVotePoints points, MemberWriteGate gate, ReportLimits reportLimits, KindReports reports,
                          AuditRecorder auditRecorder) {
        this.game = game;
        this.settings = settings;
        this.owners = owners;
        this.candidates = candidates;
        this.marks = marks;
        this.picker = picker;
        this.points = points;
        this.gate = gate;
        this.reportLimits = reportLimits;
        this.reports = reports;
        this.auditRecorder = auditRecorder;
    }

    /** {@code seen}: how often it had been changed when the member saw it. Recommends the candidate, or takes the recommend back ({@code on} false); nothing changes when it already is so. */
    @Transactional
    public void recommend(Long userId, Long id, boolean on, int seen) {
        game.requireOn();
        gate.hold(userId);
        var candidate = candidates.findLocked(id).filter(DailyVoteCandidate::isWaiting).orElseThrow(DailyVoteCandidates::gone);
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
        owners.requireNotNew(userId);
        int daily = settings.dailyRecommends();
        if (marks.countByUserIdAndKindAndCreatedAtGreaterThanEqual(userId, Kind.RECOMMEND, picker.startOfToday()) >= daily) {
            throw new BusinessException(HttpStatus.CONFLICT, "추천은 하루에 " + daily + "번까지 할 수 있습니다.");
        }
        marks.save(new DailyVoteMark(id, userId, Kind.RECOMMEND));
        candidate.recommended(1);
    }

    /** Reports the candidate; returns whether this took it down. {@code administrator}: takes it down at once. */
    @Transactional
    public boolean report(Long userId, Long id, boolean administrator, int seen) {
        game.requireOn();
        if (administrator) {
            takeDownByAdministrator(userId, id);
            return true;
        }
        gate.hold(userId);
        var candidate = reportable(userId, id);
        requireSeen(candidate, seen);
        if (reports.reported(ReportTarget.VOTE, id, userId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "이미 신고했습니다.");
        }
        owners.requireNotNew(userId);
        reportLimits.require(userId, candidate.getAuthorId());
        candidate.reported();
        var earlier = owners.reportersOf(id);
        boolean last = earlier.size() + 1 >= settings.reports();
        if (!last) {
            // The last one takes it down, so what it cost would come right back.
            points.reported(id, userId);
        }
        reports.add(ReportTarget.VOTE, id, candidate.getAuthorId(), candidate.getChoiceA() + " vs " + candidate.getChoiceB(), userId);
        if (last) {
            takeDown(candidate, earlier, null);
        }
        return last;
    }

    /** 409 when its member changed it since: what was pressed was meant for the older one. */
    private static void requireSeen(DailyVoteCandidate candidate, int seen) {
        if (candidate.isWaiting() && candidate.getEdits() != seen) {
            throw new BusinessException(HttpStatus.CONFLICT, "그사이 내용이 바뀌었습니다. 다시 보고 눌러 주세요.");
        }
    }

    /** 내리기 on the vote's page or on the reports screen, also while the game is off. */
    @Transactional
    public void takeDownByAdministrator(Long adminUserId, Long id) {
        takeDown(standing(id), owners.reportersOf(id), adminUserId);
        auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_ADMIN_REMOVE, String.valueOf(id));
    }

    /** One that waits or hangs now; past votes are over. */
    private DailyVoteCandidate standing(Long id) {
        return candidates.findLocked(id).filter(found -> found.isWaiting() || picker.isHung(id))
                .orElseThrow(DailyVoteCandidates::gone);
    }

    private DailyVoteCandidate reportable(Long userId, Long id) {
        var candidate = standing(id);
        if (candidate.getAuthorId().equals(userId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "내 후보는 신고할 수 없습니다.");
        }
        return candidate;
    }

    /** {@code reporters}: who gets back what their report cost. */
    private void takeDown(DailyVoteCandidate candidate, List<Long> reporters, Long adminUserId) {
        var id = candidate.getId();
        points.takenDown(id, candidate.isWaiting() ? null : picker.running().map(DailyVote::getVoteDate).orElseThrow(DailyVoteCandidates::gone), candidate.getAuthorId(),
                marks.usersOf(id, Kind.RECOMMEND), reporters);
        candidate.close(Status.REMOVED);
        owners.forget(id);
        reports.finish(ReportTarget.VOTE, id, adminUserId);
        picker.replace(id);
    }
}
