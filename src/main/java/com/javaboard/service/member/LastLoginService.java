package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.repository.audit.SecurityAuditLogRepository;
import jakarta.persistence.EntityManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** Keeps {@code users.last_login_at} and {@code users.last_login_ip} up to date for the admin lists. */
@Service
public class LastLoginService {

    /** How far back {@link #lastAdminSignIn} looks; the bound keeps older monthly partitions out. */
    private static final Duration LOOK_BACK = Duration.ofDays(365);

    private final EntityManager entityManager;
    private final ApplicationEventPublisher events;
    private final SecurityAuditLogRepository signIns;

    public LastLoginService(EntityManager entityManager, ApplicationEventPublisher events,
                            SecurityAuditLogRepository signIns) {
        this.entityManager = entityManager;
        this.events = events;
        this.signIns = signIns;
    }

    /**
     * When the account last signed in to the admin pages, from the security log: {@code users.last_login_at} also
     * counts the member side, where an administrator who is a member too signs in with the same account.
     */
    @Transactional(readOnly = true)
    public Optional<Instant> lastAdminSignIn(Long userId) {
        return signIns.lastTime(userId, AuditAction.ADMIN_LOGIN_SUCCESS.name(), Instant.now().minus(LOOK_BACK));
    }

    /**
     * Records a successful sign-in. A direct update, so it does not touch {@code updated_at}:
     * signing in is not a change to the account. Publishes {@link MemberSignedInEvent} (members and administrators).
     */
    @Transactional
    public void record(Long userId, String ipAddress) {
        entityManager.createQuery("update User u set u.lastLoginAt = :now, u.lastLoginIp = :ip where u.id = :id")
                .setParameter("now", Instant.now())
                .setParameter("ip", ipAddress)
                .setParameter("id", userId)
                .executeUpdate();
        events.publishEvent(new MemberSignedInEvent(userId));
    }
}
