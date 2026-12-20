package com.javaboard.repository.member;

import com.javaboard.domain.member.UserConsent;
import jakarta.persistence.LockModeType;
import com.javaboard.domain.member.UserConsentId;
import com.javaboard.domain.member.MemberStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface UserConsentRepository extends JpaRepository<UserConsent, UserConsentId>,
        JpaSpecificationExecutor<UserConsent> {

    @Query("SELECT c FROM UserConsent c WHERE c.user.id = :userId")
    List<UserConsent> findByUserId(@Param("userId") Long userId);

    /** The same, locked until the transaction ends: a job on two servers handles the member once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM UserConsent c WHERE c.user.id = :userId")
    List<UserConsent> findLockedByUserId(@Param("userId") Long userId);

    /**
     * Ids of members in {@code status} who agreed to {@code consentType} and to the marketing consent itself, after
     * {@code afterId} in id order (keyset paging; only the ids are read).
     */
    @Query("""
            SELECT c.user.id FROM UserConsent c
            WHERE c.id.consentType = :consentType AND c.agreed = true AND c.user.status = :status
              AND c.user.id > :afterId
              AND EXISTS (SELECT 1 FROM UserConsent m WHERE m.user = c.user
                          AND m.id.consentType = 'marketing' AND m.agreed = true)
            ORDER BY c.user.id
            """)
    List<Long> findMarketingRecipientIds(@Param("consentType") String consentType,
                                         @Param("status") MemberStatus status,
                                         @Param("afterId") Long afterId,
                                         Pageable page);
}
