package com.javaboard.service.ranking;

import com.javaboard.domain.ranking.MemberRanking;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** A purged member's places in the member rankings are deleted with them. */
@Component
public class RankingMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public RankingMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(MemberRanking.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "delete from MemberRanking r where r.userId = :id");
    }
}
