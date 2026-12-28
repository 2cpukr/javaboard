package com.javaboard.service.report;

import com.javaboard.domain.report.BoardReport;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Reports stay after a member is purged: their reports lose the reporter, reports about them lose the author, and
 * reports they handled lose the handler.
 */
@Component
public class BoardReportMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public BoardReportMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(BoardReport.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "update BoardReport r set r.reporterId = null where r.reporterId = :id");
        MemberDataCleaner.execute(entityManager, userId,
                "update BoardReport r set r.targetAuthorId = null where r.targetAuthorId = :id");
        MemberDataCleaner.execute(entityManager, userId, "update BoardReport r set r.handledBy = null where r.handledBy = :id");
        MemberDataCleaner.execute(entityManager, userId, "update BoardReport r set r.falseBy = null where r.falseBy = :id");
    }
}
