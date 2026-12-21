package com.javaboard.service.slowquery;

import com.javaboard.domain.slowquery.SlowQuery;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** The slow query records stay after a member is purged, without the member. */
@Component
public class SlowQueryMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public SlowQueryMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(SlowQuery.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "update SlowQuery q set q.userId = null where q.userId = :id");
    }
}
