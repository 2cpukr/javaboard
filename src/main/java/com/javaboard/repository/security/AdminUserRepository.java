package com.javaboard.repository.security;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.security.AdminUser;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AdminUserRepository extends JpaRepository<AdminUser, Long> {

    Optional<AdminUser> findByUser_Id(Long userId);

    /** Locks the administrator's row until the transaction ends ({@code AdminAccounts.hold}). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a.id from AdminUser a where a.id = :id")
    Optional<Long> lockRow(@Param("id") Long id);

    /** Whether the administrator is trusted to give menu permissions ({@link AdminUser#isMenuGranter()}). */
    boolean existsByIdAndMenuGranterTrueAndIsActiveTrue(Long id);

    boolean existsByAdminRole(AdminRole adminRole);

    /** Admin accounts whose user is not in the given status (e.g. not WITHDRAWN), with the user loaded. */
    @EntityGraph(attributePaths = "user")
    List<AdminUser> findAllByUser_StatusNotOrderByIdAsc(MemberStatus userStatus);

    Optional<AdminUser> findByIdAndUser_Id(Long id, Long userId);

    /** Which of these users are administrator accounts that are not deleted. */
    @Query("select a.user.id from AdminUser a where a.user.id in :userIds "
            + "and a.user.status <> com.javaboard.domain.member.MemberStatus.WITHDRAWN")
    List<Long> findLiveUserIds(Collection<Long> userIds);

    /** {@code [userId, publicId]} of the active administrator accounts that are not deleted (members cannot block them). */
    @Query("select a.user.id, a.user.publicId from AdminUser a where a.isActive = true "
            + "and a.user.status <> com.javaboard.domain.member.MemberStatus.WITHDRAWN")
    List<Object[]> findActiveUserKeys();

    boolean existsByIdAndUser_IdAndIsActiveTrueAndUser_StatusAndAdminRoleIn(
            Long id, Long userId, MemberStatus userStatus, Collection<AdminRole> adminRoles);
}
