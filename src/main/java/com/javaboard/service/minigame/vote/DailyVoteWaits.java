package com.javaboard.service.minigame.vote;

import com.javaboard.exception.BusinessException;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.posting.NewMemberSettings;
import com.javaboard.service.posting.PostingWait;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Who may not put up a candidate yet: a new member, and one who put one up within the week. The page tells it in place of
 * the form (user request 2026-12-29), and sending one anyway is refused.
 */
@Component
public class DailyVoteWaits {

    static final Duration BETWEEN = Duration.ofDays(7);

    private final NewMemberSettings newMembers;
    private final MemberRecords members;
    private final DailyVoteCandidateRepository candidates;
    private final DisplayTime times;

    public DailyVoteWaits(NewMemberSettings newMembers, MemberRecords members, DailyVoteCandidateRepository candidates,
                          DisplayTime times) {
        this.newMembers = newMembers;
        this.members = members;
        this.candidates = candidates;
        this.times = times;
    }

    /** From when the member may put up a candidate; empty when they may now. */
    @Transactional(readOnly = true)
    public Optional<PostingWait> candidate(Long userId) {
        var now = Instant.now();
        return members.joinedAt(userId).map(joined -> joined.plus(newMemberFor())).filter(now::isBefore)
                .map(until -> wait(until, "가입하고 " + newMembers.days() + "일이 지나야 후보를 올릴 수 있습니다.", "올릴 수 있습니다."))
                .or(() -> candidates.lastPutUp(userId).map(last -> last.plus(BETWEEN)).filter(now::isBefore)
                        .map(until -> wait(until, "후보는 " + BETWEEN.toDays() + "일에 하나만 올릴 수 있습니다.", "다시 올릴 수 있습니다.")));
    }

    /** 409 while {@link #candidate} tells to wait. */
    void requireCandidate(Long userId) {
        candidate(userId).ifPresent(wait -> {
            throw new BusinessException(HttpStatus.CONFLICT, wait.message());
        });
    }

    /** 409 for a member who signed up within the days a member counts as new. */
    void requireNotNew(Long userId) {
        int days = newMembers.days();
        if (days > 0 && members.joinedAt(userId).map(joined -> Instant.now().isBefore(joined.plus(newMemberFor()))).orElse(true)) {
            throw new BusinessException(HttpStatus.CONFLICT, "가입하고 " + days + "일이 지나면 할 수 있습니다.");
        }
    }

    private Duration newMemberFor() {
        return Duration.ofDays(newMembers.days());
    }

    private PostingWait wait(Instant until, String reason, String may) {
        return new PostingWait(until, reason, times.from(until), may);
    }
}
