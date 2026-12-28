package com.javaboard.service.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository.CandidateText;
import com.javaboard.service.wordfilter.WordScanItem;
import com.javaboard.service.wordfilter.WordScanPages;
import com.javaboard.service.wordfilter.WordScanSource;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.util.function.Predicate;

/** Members' candidates for the daily vote, for the administrator's word search; a hit is named by its writer. */
@Component
public class DailyVoteWordScan implements WordScanSource {

    private final DailyVoteCandidateRepository candidates;

    public DailyVoteWordScan(DailyVoteCandidateRepository candidates) {
        this.candidates = candidates;
    }

    @Override
    public String kind() {
        return "daily-vote";
    }

    @Override
    public String label() {
        return DailyVoteGame.NAME;
    }

    @Override
    public int order() {
        return 45;
    }

    @Override
    public int scan(Predicate<WordScanItem> visitor) {
        return WordScanPages.scan((before, size) -> candidates.findTextsBefore(before, Status.REMOVED, Limit.of(size)),
                CandidateText::id, row -> new WordScanItem(row.choiceA() + " vs " + row.choiceB(), row.nickname(),
                        DailyVoteGame.NAME, DailyVoteGame.PATH, row.createdAt()), visitor);
    }
}
