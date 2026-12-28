package com.javaboard.service.minigame.vote;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.minigame.vote.DailyVote;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status;
import com.javaboard.domain.minigame.vote.DailyVoteMark.Kind;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.repository.minigame.vote.DailyVoteMarkRepository;
import com.javaboard.repository.minigame.vote.DailyVoteRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.report.KindReports;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * What an administrator does with a candidate, on the vote's page or on the reports screen, also while the game is off:
 * takes it down (내리기), closes it as secret (비밀로 닫기) or opens it again. Enough reports close it by themselves.
 * Closing changes nothing else (user decision 2026-12-28): nobody gets points back or loses any, what was voted and
 * recommended stays, and the days run on, so one that is not opened again in its time is hung over or missed as it is.
 */
@Service
public class DailyVoteDesk {

    private final DailyVoteCandidates owners;
    private final DailyVoteCandidateRepository candidates;
    private final DailyVoteRepository votes;
    private final DailyVoteMarkRepository marks;
    private final DailyVotePicker picker;
    private final DailyVotePoints points;
    private final KindReports reports;
    private final AuditRecorder auditRecorder;

    public DailyVoteDesk(DailyVoteCandidates owners, DailyVoteCandidateRepository candidates, DailyVoteRepository votes,
                         DailyVoteMarkRepository marks, DailyVotePicker picker, DailyVotePoints points, KindReports reports,
                         AuditRecorder auditRecorder) {
        this.owners = owners;
        this.candidates = candidates;
        this.votes = votes;
        this.marks = marks;
        this.picker = picker;
        this.points = points;
        this.reports = reports;
        this.auditRecorder = auditRecorder;
    }

    /** Whoever reported it in time gets back what that cost, and what was given for one that hangs now is taken back. */
    @Transactional
    public void takeDown(Long adminUserId, Long id) {
        var candidate = standing(id);
        var hungOn = picker.running().filter(vote -> id.equals(vote.getCandidateId())).map(DailyVote::getVoteDate).orElse(null);
        List<Long> recommenders = hungOn == null ? List.of() : marks.usersOf(id, Kind.RECOMMEND);
        points.takenDown(id, hungOn, candidate.getAuthorId(), recommenders, owners.paidBack(id));
        candidate.close(Status.REMOVED);
        owners.forget(id);
        reports.finish(ReportTarget.VOTE, id, adminUserId);
        picker.remove(id);
        auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_ADMIN_REMOVE, String.valueOf(id));
    }

    /** Also for one its reports closed: its reports are then done. */
    @Transactional
    public void close(Long adminUserId, Long id) {
        hide(standing(id), true);
        reports.finish(ReportTarget.VOTE, id, adminUserId);
        auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_ADMIN_CLOSE, String.valueOf(id));
    }

    /** Its reports are left open, for an administrator to look at. */
    @Transactional(propagation = Propagation.MANDATORY)
    void closeByReports(DailyVoteCandidate candidate) {
        hide(candidate, true);
    }

    /** There was nothing in the reports it had: they do not count towards closing it again. */
    @Transactional
    public void open(Long adminUserId, Long id) {
        var candidate = candidates.findLocked(id).filter(found -> found.isHidden() && found.getStatus() != Status.REMOVED)
                .orElseThrow(DailyVoteCandidates::gone);
        hide(candidate, false);
        reports.dismiss(ReportTarget.VOTE, id, adminUserId);
        auditRecorder.recordAdminAction(AuditAction.DAILY_VOTE_ADMIN_OPEN, String.valueOf(id));
    }

    private void hide(DailyVoteCandidate candidate, boolean secret) {
        candidate.hide(secret);
        votes.hideOf(candidate.getId(), secret);
    }

    private DailyVoteCandidate standing(Long id) {
        return candidates.findLocked(id).filter(found -> isStanding(found, picker.isHung(id)))
                .orElseThrow(DailyVoteCandidates::gone);
    }

    /** Whether something can still be done with it: a past vote is over, unless it is closed. */
    static boolean isStanding(DailyVoteCandidate candidate, boolean hung) {
        return candidate.isDeletable() || candidate.getStatus() == Status.PICKED && (hung || candidate.isHidden());
    }
}
