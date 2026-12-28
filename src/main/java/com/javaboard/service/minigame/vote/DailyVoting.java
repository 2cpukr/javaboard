package com.javaboard.service.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVoteBallot;
import com.javaboard.domain.minigame.vote.VoteChoice;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.minigame.vote.DailyVoteBallotRepository;
import com.javaboard.repository.minigame.vote.DailyVoteRepository;
import com.javaboard.service.member.MemberWriteGate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Votes in the vote of now: once a member, not to be changed, with the points for it. */
@Service
public class DailyVoting {

    static final String CHANGED = "vs가 바뀌었습니다. 다시 골라 주세요.";
    static final String ALREADY = "이미 골랐습니다.";

    private final DailyVoteGame game;
    private final DailyVoteRepository votes;
    private final DailyVoteBallotRepository ballots;
    private final DailyVotePicker picker;
    private final DailyVotePoints points;
    private final MemberWriteGate gate;

    public DailyVoting(DailyVoteGame game, DailyVoteRepository votes, DailyVoteBallotRepository ballots,
                       DailyVotePicker picker, DailyVotePoints points, MemberWriteGate gate) {
        this.game = game;
        this.votes = votes;
        this.ballots = ballots;
        this.picker = picker;
        this.points = points;
        this.gate = gate;
    }

    /** {@code voteId} is the vote the member saw: 409 when it is over, or the question changed, since. */
    @Transactional
    public void vote(Long userId, Long voteId, VoteChoice choice) {
        game.requireOn();
        gate.hold(userId);
        var vote = picker.running().filter(found -> found.getId().equals(voteId))
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, CHANGED));
        if (vote.isHidden()) {
            throw new BusinessException(HttpStatus.CONFLICT, "비밀로 닫힌 vs입니다.");
        }
        if (ballots.findByVoteIdAndUserId(voteId, userId).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, ALREADY);
        }
        ballots.saveAndFlush(new DailyVoteBallot(voteId, userId, choice));
        if (choice == VoteChoice.A) {
            votes.countA(voteId);
        } else {
            votes.countB(voteId);
        }
        points.voted(vote.getVoteDate(), userId);
    }
}
