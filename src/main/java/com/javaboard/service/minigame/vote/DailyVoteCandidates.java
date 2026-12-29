package com.javaboard.service.minigame.vote;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.dto.minigame.vote.DailyVotePhotoChange;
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
import java.util.Optional;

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
    private final DailyVotePhotos photos;

    public DailyVoteCandidates(DailyVoteGame game, DailyVoteCandidateRepository candidates, MemberRecords members,
                               NewMemberSettings newMembers, MemberWriteGate gate, AuditRecorder auditRecorder,
                               DailyVoteMarkRepository marks, KindReports reports, DailyVotePoints points,
                               DailyVoteSettings settings, DailyVotePhotos photos) {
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
        this.photos = photos;
    }

    @Transactional
    public void add(Long userId, String typedA, String typedB, List<DailyVotePhotoChange> photoChanges) {
        game.requireOn();
        var words = Words.of(typedA, typedB);
        requireNotNew(userId);
        gate.hold(userId);
        if (candidates.existsByAuthorIdAndCreatedAtAfter(userId, Instant.now().minus(BETWEEN))) {
            throw new BusinessException(HttpStatus.CONFLICT, "후보는 " + BETWEEN.toDays() + "일에 하나만 올릴 수 있습니다.");
        }
        requireNew(words, 0L);
        var saved = candidates.save(new DailyVoteCandidate(userId, words.a(), words.b()));
        change(saved.getId(), userId, photoChanges);
    }

    /** The two choices as they are kept; 400 when they cannot be. */
    private record Words(String a, String b) {

        static Words of(String typedA, String typedB) {
            var words = new Words(DailyVoteText.clean(typedA, "choiceA"), DailyVoteText.clean(typedB, "choiceB"));
            if (words.a.equalsIgnoreCase(words.b)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "choiceB", "서로 다른 둘을 적어 주세요.");
            }
            return words;
        }
    }

    /** 409 when another candidate ({@code but}: not this one) says the same. */
    private void requireNew(Words words, Long but) {
        if (candidates.existsSame(Status.WAITING, words.a().toLowerCase(Locale.ROOT), words.b().toLowerCase(Locale.ROOT), but)) {
            throw new BusinessException(HttpStatus.CONFLICT, "같은 후보가 이미 있습니다. 목록에 있으면 그 후보를 추천해 주세요.");
        }
    }

    /** The member's candidate for its form; 409 once it may not be changed any more. */
    @Transactional(readOnly = true)
    public DailyVoteCandidate toEdit(Long userId, Long id) {
        game.requireOn();
        return editable(candidates.findById(id), userId);
    }

    /**
     * The member changes the words and the photos while nobody has recommended or reported the candidate.
     */
    @Transactional
    public void edit(Long userId, Long id, String typedA, String typedB, List<DailyVotePhotoChange> photoChanges) {
        game.requireOn();
        var words = Words.of(typedA, typedB);
        gate.hold(userId);
        var candidate = editable(candidates.findLocked(id), userId);
        requireNew(words, id);
        candidate.edit(words.a(), words.b());
        change(id, userId, photoChanges);
    }

    private void change(Long id, Long userId, List<DailyVotePhotoChange> photoChanges) {
        for (var photo : photoChanges) {
            if (photo.isNew() || photo.gone()) {
                photos.deleteOf(id, photo.side());
            }
            if (photo.isNew()) {
                photos.putOnCandidate(id, photo.side(), userId, true, photo.file());
            }
        }
    }

    /** The refusal does not tell that somebody reported it. */
    private static DailyVoteCandidate editable(Optional<DailyVoteCandidate> found, Long userId) {
        var candidate = found.filter(own -> own.isWaiting() && own.getAuthorId().equals(userId)).orElseThrow(DailyVoteCandidates::gone);
        if (!candidate.isEditable()) {
            throw new BusinessException(HttpStatus.CONFLICT, "추천을 받았거나 확인 중인 후보는 고칠 수 없습니다.");
        }
        return candidate;
    }

    /**
     * The member takes their own candidate back while it waits or once it is missed, and may put up another at once; not one
     * that was reported or closed, which stays as taken down for the limit of one a week, so that its reports do not start
     * over. Whoever reported it gets their points back, as when it is taken down, but not once it was closed: its member and
     * its reporters then both bear it (user decision 2026-12-28).
     */
    @Transactional
    public void deleteOwn(Long userId, Long id) {
        var candidate = candidates.findLocked(id)
                .filter(found -> found.isDeletable() && found.getAuthorId().equals(userId)).orElseThrow(DailyVoteCandidates::gone);
        var reporters = candidate.isHidden() ? List.<Long>of() : reportersOf(id);
        points.takenDown(id, null, userId, List.of(), reporters);
        forget(id);
        if (reporters.isEmpty() && !candidate.isHidden()) {
            candidates.delete(candidate);
        } else {
            candidate.close(Status.REMOVED);
        }
        auditRecorder.recordMemberAction(AuditAction.DAILY_VOTE_DELETE, members.reference(userId), "id=" + id);
    }

    /** What goes with a candidate that is taken back or down: its marks and its photos. */
    void forget(Long id) {
        marks.deleteOf(id);
        photos.deleteOf(id);
    }

    /** Whose reports of the candidate still count towards closing it, and are paid back when its member deletes it. */
    List<Long> reportersOf(Long id) {
        return reports.counted(ReportTarget.VOTE, id, reportsSince());
    }

    /** Who is paid back when an administrator takes it down: also those whose reports closed it. */
    List<Long> paidBack(Long id) {
        return reports.countedOrDone(ReportTarget.VOTE, id, reportsSince());
    }

    private Instant reportsSince() {
        return Instant.now().minus(Duration.ofDays(settings.reportDays()));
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
