package com.javaboard.service.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVoteCandidate;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.service.report.ReportedKind;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

/** Reported candidates on the administrators' reports screen: waiting, missed, hung now, a past one that stays, or closed. */
@Component
class DailyVoteReported implements ReportedKind {

    private static final String PAGE = "/games/vote";

    private final DailyVoteCandidateRepository candidates;
    private final DailyVotePicker picker;
    private final DailyVoteDesk desk;

    DailyVoteReported(DailyVoteCandidateRepository candidates, DailyVotePicker picker, DailyVoteDesk desk) {
        this.candidates = candidates;
        this.picker = picker;
        this.desk = desk;
    }

    @Override
    public ReportTarget target() {
        return ReportTarget.VOTE;
    }

    @Override
    public Map<Long, Place> places(Collection<Long> ids) {
        var hung = picker.hungCandidate();
        return candidates.findAllById(ids).stream()
                .filter(candidate -> candidate.getStatus() != DailyVoteCandidate.Status.REMOVED)
                .collect(Collectors.toMap(DailyVoteCandidate::getId, candidate -> place(candidate, hung.orElse(null))));
    }

    private static Place place(DailyVoteCandidate candidate, Long hung) {
        boolean isHung = candidate.getId().equals(hung);
        var label = candidate.isHidden() ? "비밀" : switch (candidate.getStatus()) {
            case WAITING -> "다음 후보";
            case MISSED -> "미진행";
            default -> isHung ? "지금 걸린 것" : "지난 투표";
        };
        return new Place(label, candidate.getStatus() == DailyVoteCandidate.Status.MISSED ? PAGE + "?missed=true" : PAGE,
                DailyVoteDesk.isStanding(candidate, isHung), candidate.isHidden());
    }

    @Override
    public void takeDown(Long adminUserId, Long id) {
        desk.takeDown(adminUserId, id);
    }

    @Override
    public void close(Long adminUserId, Long id) {
        desk.close(adminUserId, id);
    }

    @Override
    public void open(Long adminUserId, Long id) {
        desk.open(adminUserId, id);
    }
}
