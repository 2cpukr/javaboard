package com.javaboard.service.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVoteBallot;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate;
import com.javaboard.domain.minigame.vote.DailyVoteMark;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** A purged member's candidates, recommends, reports and today's choice are deleted with them; the counts stay as numbers. */
@Component
public class DailyVoteMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public DailyVoteMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(DailyVoteMark.class, DailyVoteBallot.class, DailyVoteCandidate.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "delete from DailyVoteBallot b where b.userId = :id");
        MemberDataCleaner.execute(entityManager, userId, "delete from DailyVoteMark m where m.userId = :id "
                + "or m.candidateId in (select c.id from DailyVoteCandidate c where c.authorId = :id)");
        MemberDataCleaner.execute(entityManager, userId, "update DailyVote v set v.candidateId = null "
                + "where v.candidateId in (select c.id from DailyVoteCandidate c where c.authorId = :id)");
        MemberDataCleaner.execute(entityManager, userId, "delete from DailyVoteCandidate c where c.authorId = :id");
    }
}
