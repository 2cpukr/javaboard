package com.javaboard.service.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVoteCandidate;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.service.report.ReportedKind;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

/** Reported candidates on the administrators' reports screen: waiting, today's vote, or a past one that stays. */
@Component
class DailyVoteReported implements ReportedKind {

    private static final String PAGE = "/games/vote";

    private final DailyVoteCandidateRepository candidates;
    private final DailyVotePicker picker;
    private final DailyVoteMarks marks;

    DailyVoteReported(DailyVoteCandidateRepository candidates, DailyVotePicker picker, DailyVoteMarks marks) {
        this.candidates = candidates;
        this.picker = picker;
        this.marks = marks;
    }

    @Override
    public ReportTarget target() {
        return ReportTarget.VOTE;
    }

    @Override
    public Map<Long, Place> places(Collection<Long> ids) {
        var today = picker.todaysCandidate();
        return candidates.findAllById(ids).stream()
                .filter(candidate -> candidate.getStatus() != DailyVoteCandidate.Status.REMOVED)
                .collect(Collectors.toMap(DailyVoteCandidate::getId, candidate -> place(candidate, today.orElse(null))));
    }

    private static Place place(DailyVoteCandidate candidate, Long today) {
        if (candidate.isWaiting()) {
            return new Place("다음 후보", PAGE, true);
        }
        return candidate.getId().equals(today) ? new Place("오늘 걸린 것", PAGE, true) : new Place("지난 투표", PAGE, false);
    }

    @Override
    public void takeDown(Long adminUserId, Long id) {
        marks.takeDownByAdministrator(adminUserId, id);
    }
}
