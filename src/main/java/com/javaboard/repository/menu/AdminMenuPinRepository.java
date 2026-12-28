package com.javaboard.repository.menu;

import com.javaboard.domain.menu.AdminMenuPin;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Set;

public interface AdminMenuPinRepository extends JpaRepository<AdminMenuPin, Long> {

    /** The groups the administrator keeps open. */
    @Query("SELECT p.groupId FROM AdminMenuPin p WHERE p.adminUserId = :adminUserId")
    Set<Long> findGroupIds(@Param("adminUserId") Long adminUserId);

    boolean existsByAdminUserIdAndGroupId(Long adminUserId, Long groupId);

    @Modifying
    @Query("DELETE FROM AdminMenuPin p WHERE p.adminUserId = :adminUserId AND p.groupId = :groupId")
    void unpin(@Param("adminUserId") Long adminUserId, @Param("groupId") Long groupId);
}
