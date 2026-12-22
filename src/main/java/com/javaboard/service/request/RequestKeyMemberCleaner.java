package com.javaboard.service.request;

import com.javaboard.domain.request.RequestKey;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** A purged member's request keys are deleted with them. */
@Component
public class RequestKeyMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public RequestKeyMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(RequestKey.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "delete from RequestKey k where k.id.userId = :id");
    }
}
