package com.javaboard.service.attachment;

import com.javaboard.domain.attachment.UploadUsage;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** A purged member's daily upload usage is deleted with them. */
@Component
public class UploadUsageMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public UploadUsageMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(UploadUsage.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "delete from UploadUsage u where u.userId = :id");
    }
}
