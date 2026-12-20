package com.javaboard.service.auditlog;

import com.javaboard.domain.audit.AdminAuditLog;
import com.javaboard.domain.audit.BoardAuditLog;
import com.javaboard.domain.audit.MemberAuditLog;
import com.javaboard.domain.audit.SecurityAuditLog;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Audit logs outlive a purged member and keep pointing at the empty former member, whose username is by then their
 * alias ({@code FormerMemberAlias}, set before the cleaners run): the screens name the rows by it, and the username the
 * rows wrote first in their detail ({@code username=…}, {@link AuditRecorder}) is replaced by it too, so every trace
 * of the member reads as the same unnamed person.
 */
@Component
public class AuditLogMemberCleaner implements MemberDataCleaner {

    private static final List<Class<?>> LOGS =
            List.of(AdminAuditLog.class, MemberAuditLog.class, BoardAuditLog.class, SecurityAuditLog.class);

    private final EntityManager entityManager;

    public AuditLogMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return LOGS;
    }

    @Override
    public void clean(Long userId) {
        var alias = entityManager.createQuery("select u.username from User u where u.id = :id", String.class)
                .setParameter("id", userId).getSingleResult();
        for (var log : LOGS) {
            entityManager.createQuery("update " + log.getSimpleName() + " l set l.detail = concat('username=', :alias, "
                            + "case when locate(', ', l.detail) > 0 then substring(l.detail, locate(', ', l.detail)) "
                            + "else '' end) where l.user.id = :id and l.detail like 'username=%'")
                    .setParameter("alias", alias).setParameter("id", userId).executeUpdate();
        }
    }
}
