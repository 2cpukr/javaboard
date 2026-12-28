package com.javaboard.repository.notification;

import com.javaboard.domain.notification.NotificationGroup;
import com.javaboard.domain.notification.NotificationGroupOff;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Set;

public interface NotificationGroupOffRepository extends JpaRepository<NotificationGroupOff, Long> {

    @Query("select o.group from NotificationGroupOff o where o.userId = :userId")
    Set<NotificationGroup> findGroupsOf(@Param("userId") Long userId);

    boolean existsByUserIdAndGroup(Long userId, NotificationGroup group);

    @Modifying
    @Query("delete from NotificationGroupOff o where o.userId = :userId and o.group = :group")
    void switchOn(@Param("userId") Long userId, @Param("group") NotificationGroup group);
}
