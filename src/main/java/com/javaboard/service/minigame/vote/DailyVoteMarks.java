package com.javaboard.service.minigame.vote;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status;
import com.javaboard.domain.minigame.vote.DailyVoteMark;
import com.javaboard.domain.minigame.vote.DailyVoteMark.Kind;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.repository.minigame.vote.DailyVoteMarkRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberWriteGate;
import com.javaboard.service.report.ReportLimits;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Members' recommends, which decide the coming votes, and reports: enough of them take a candidate down without an
 * administrator, also one that is today's vote. A report counts for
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
    private final AuditRecorder auditRecorder;

    public DailyVoteMarks(DailyVoteGame game, DailyVoteSettings settings, DailyVoteCandidates owners,
                          DailyVoteCandidateRepository candidates, DailyVoteMarkRepository marks, DailyVotePicker picker,
                          DailyVotePoints points, MemberWriteGate gate, ReportLimits reportLimits, AuditRecorder auditRecorder) {
        this.game = game;
        this.settings = settings;
        this.owners = owners;
        this.candidates = candidates;
        this.marks = marks;
        this.picker = picker;
        this.points = points;
        this.gate = gate;
        this.reportLimits = reportLimits;
        this.auditRecorder = auditRecorder;
    }

    /** Recommends the candidate, or takes the recommend back ({@code on} false); nothing changes when it already is so. */
    @Transactional
    public void recommend(Long userId, Long id, boolean on) {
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
    public boolean report(Long userId, Long id, boolean administrator) {
        game.requireOn();
        if (administrator) {
            takeDown(standing(id));
            auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_ADMIN_REMOVE, String.valueOf(id));
            return true;
        }
        gate.hold(userId);
        var candidate = reportable(userId, id);
        if (marks.findByCandidateIdAndUserIdAndKind(id, userId, Kind.REPORT).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "이미 신고했습니다.");
        }
        owners.requireNotNew(userId);
        reportLimits.require(userId, candidate.getAuthorId());
        candidate.reported();
        if (owners.reportersOf(id).size() + 1 >= settings.reports()) {
            // This one takes it down, so what it cost would come right back.
            takeDown(candidate);
            return true;
        }
        points.reported(id, userId);
        marks.save(new DailyVoteMark(id, userId, Kind.REPORT));
        return false;
    }

    /** One that waits or is today's vote; past votes are over. */
    private DailyVoteCandidate standing(Long id) {
        return candidates.findLocked(id).filter(found -> found.isWaiting() || picker.isToday(id))
                .orElseThrow(DailyVoteCandidates::gone);
    }

    private DailyVoteCandidate reportable(Long userId, Long id) {
        var candidate = standing(id);
        if (candidate.getAuthorId().equals(userId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "내 후보는 신고할 수 없습니다.");
        }
        return candidate;
    }

    private void takeDown(DailyVoteCandidate candidate) {
        var id = candidate.getId();
        points.takenDown(id, candidate.isWaiting() ? null : picker.today(), candidate.getAuthorId(),
                marks.usersOf(id, Kind.RECOMMEND, Limit.of(DailyVoteSettings.MAX_COUNT)), owners.reportersOf(id));
        candidate.close(Status.REMOVED);
        marks.deleteOf(id, List.of(Kind.values()));
        picker.replaceToday(id);
    }
}
