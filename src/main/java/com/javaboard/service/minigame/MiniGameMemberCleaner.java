package com.javaboard.service.minigame;

import com.javaboard.domain.minigame.MiniGamePlay;
import com.javaboard.domain.minigame.SutdaRound;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** A purged member's daily round counts and unanswered round of 섯다 are deleted with them. */
@Component
public class MiniGameMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public MiniGameMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(MiniGamePlay.class, SutdaRound.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "delete from MiniGamePlay p where p.id.userId = :id");
        MemberDataCleaner.execute(entityManager, userId, "delete from SutdaRound r where r.userId = :id");
    }
}
