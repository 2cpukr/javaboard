package com.javaboard.service.marketing;

import com.javaboard.domain.marketing.MarketingFailure;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** The mailings that did not reach a member are forgotten with the member; how many failed stays on the mailing. */
@Component
public class MarketingFailureMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public MarketingFailureMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(MarketingFailure.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "delete from MarketingFailure f where f.userId = :id");
    }
}
