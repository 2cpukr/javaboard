package com.javaboard.service.ratelimit;

import com.javaboard.domain.ratelimit.RateLimitLog;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** The request limit records stay after a member is purged, without the member. */
@Component
public class RateLimitMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public RateLimitMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(RateLimitLog.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "update RateLimitLog l set l.userId = null where l.userId = :id");
    }
}
