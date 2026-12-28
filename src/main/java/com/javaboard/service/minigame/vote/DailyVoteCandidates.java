package com.javaboard.service.minigame.vote;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.repository.minigame.vote.DailyVoteMarkRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.member.MemberWriteGate;
import com.javaboard.service.posting.NewMemberSettings;
import com.javaboard.service.report.KindReports;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/** Members' candidates for the coming votes: one a week each, not from new members, and their own to delete while waiting. */
@Service
public class DailyVoteCandidates {

    static final String GONE = "이미 걸렸거나 없어진 후보입니다.";
    static final Duration BETWEEN = Duration.ofDays(7);

    private final DailyVoteGame game;
    private final DailyVoteCandidateRepository candidates;
    private final MemberRecords members;
    private final NewMemberSettings newMembers;
    private final MemberWriteGate gate;
    private final AuditRecorder auditRecorder;
    private final DailyVoteMarkRepository marks;
    private final KindReports reports;
    private final DailyVotePoints points;
    private final DailyVoteSettings settings;

    public DailyVoteCandidates(DailyVoteGame game, DailyVoteCandidateRepository candidates, MemberRecords members,
                               NewMemberSettings newMembers, MemberWriteGate gate, AuditRecorder auditRecorder,
                               DailyVoteMarkRepository marks, KindReports reports, DailyVotePoints points,
                               DailyVoteSettings settings) {
        this.game = game;
        this.candidates = candidates;
        this.members = members;
        this.newMembers = newMembers;
        this.gate = gate;
        this.auditRecorder = auditRecorder;
        this.marks = marks;
        this.reports = reports;
        this.points = points;
        this.settings = settings;
    }

    @Transactional
    public void add(Long userId, String typedA, String typedB) {
        game.requireOn();
        var a = DailyVoteText.clean(typedA, "choiceA");
        var b = DailyVoteText.clean(typedB, "choiceB");
        if (a.equalsIgnoreCase(b)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "choiceB", "서로 다른 둘을 적어 주세요.");
        }
        requireNotNew(userId);
        gate.hold(userId);
        if (candidates.existsByAuthorIdAndCreatedAtAfter(userId, Instant.now().minus(BETWEEN))) {
            throw new BusinessException(HttpStatus.CONFLICT, "후보는 " + BETWEEN.toDays() + "일에 하나만 올릴 수 있습니다.");
        }
        if (candidates.existsSame(Status.WAITING, a.toLowerCase(Locale.ROOT), b.toLowerCase(Locale.ROOT))) {
            throw new BusinessException(HttpStatus.CONFLICT, "같은 후보가 이미 있습니다. 그 후보를 추천해 주세요.");
        }
        candidates.save(new DailyVoteCandidate(userId, a, b));
    }

    /**
     * The member takes their own candidate back while it waits, and may put up another at once; not one that was
     * reported, which stays as taken down for the limit of one a week, so that its reports do not start over.
     */
    @Transactional
    public void deleteOwn(Long userId, Long id) {
        var candidate = candidates.findLocked(id)
                .filter(found -> found.isWaiting() && found.getAuthorId().equals(userId)).orElseThrow(DailyVoteCandidates::gone);
        // Whoever reported it gets their points back, as when reports take it down.
        var reporters = reportersOf(id);
        points.takenDown(id, null, userId, List.of(), reporters);
        marks.deleteOf(id);
        if (reporters.isEmpty()) {
            candidates.delete(candidate);
        } else {
            candidate.close(Status.REMOVED);
        }
        auditRecorder.recordMemberAction(AuditAction.DAILY_VOTE_DELETE, members.reference(userId), "id=" + id);
    }

    /** Whose reports of the candidate still count, and are paid back when it goes. */
    List<Long> reportersOf(Long id) {
        return reports.counted(ReportTarget.VOTE, id, Instant.now().minus(Duration.ofDays(settings.reportDays())));
    }

    /** 409 for a member who signed up within the days a member counts as new. */
    void requireNotNew(Long userId) {
        int days = newMembers.days();
        if (days > 0 && members.joinedAt(userId)
                .map(joined -> joined.isAfter(Instant.now().minus(Duration.ofDays(days)))).orElse(true)) {
            throw new BusinessException(HttpStatus.CONFLICT, "가입하고 " + days + "일이 지나면 할 수 있습니다.");
        }
    }

    static BusinessException gone() {
        return new BusinessException(HttpStatus.CONFLICT, GONE);
    }
}
