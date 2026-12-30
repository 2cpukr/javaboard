package com.javaboard.service.board;

import com.javaboard.domain.board.BoardListChoice;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** What a purged member left on over boards' lists goes. */
@Component
public class ListChoiceMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public ListChoiceMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(BoardListChoice.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "delete from BoardListChoice c where c.userId = :id");
    }
}
