package com.javaboard.service.answer;

import com.javaboard.domain.answer.AnswerUse;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** A purged member's count of answers is deleted with them. */
@Component
class AnswerUseMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    AnswerUseMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(AnswerUse.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "delete from AnswerUse u where u.user.id = :id");
    }
}
