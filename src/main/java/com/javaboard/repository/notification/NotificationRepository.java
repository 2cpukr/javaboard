package com.javaboard.repository.notification;

import com.javaboard.domain.notification.Notification;
import com.javaboard.domain.notification.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByUserId(Long userId, Pageable pageable);

    /** The member's unread notifications only (index {@code idx_notifications_unread}). */
    Page<Notification> findByUserIdAndReadAtIsNull(Long userId, Pageable pageable);

    long countByUserId(Long userId);

    long countByUserIdAndReadAtIsNull(Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Notification n set n.readAt = :now where n.userId = :userId and n.readAt is null")
    int markAllRead(@Param("userId") Long userId, @Param("now") Instant now);

    /** Marks read the member's notifications of this type about this target (e.g. a message they opened). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Notification n set n.readAt = :now where n.userId = :userId and n.type = :type "
            + "and n.targetId = :targetId and n.readAt is null")
    int markRead(@Param("userId") Long userId, @Param("type") NotificationType type, @Param("targetId") Long targetId,
                 @Param("now") Instant now);

    /** Per member, how many of their notifications made before {@code before} are unread (removing old ones). */
    @Query("select n.userId, count(n) from Notification n where n.createdAt < :before and n.readAt is null group by n.userId")
    List<Object[]> countUnreadBefore(@Param("before") Instant before);

    @Modifying
    @Query("delete from Notification n where n.createdAt < :before")
    int deleteBefore(@Param("before") Instant before);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Notification n where n.userId = :userId")
    int deleteAllOf(@Param("userId") Long userId);
}
