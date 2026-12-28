package com.javaboard.repository.notification;

import com.javaboard.domain.notification.Notification;
import com.javaboard.domain.notification.NotificationType;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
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

    /** The member's unread notifications of these kinds about these comments, or of {@code postType} about this post. */
    @Query("select n.id from Notification n where n.userId = :userId and n.readAt is null "
            + "and (n.type in :commentTypes and n.targetId in :commentIds or n.type = :postType and n.targetId = :articleId)")
    List<Long> findUnreadAbout(@Param("userId") Long userId, @Param("commentTypes") Collection<NotificationType> commentTypes,
                               @Param("commentIds") Collection<Long> commentIds, @Param("postType") NotificationType postType,
                               @Param("articleId") Long articleId, Limit limit);

    /** Marks read those of these notifications that are the member's and unread. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Notification n set n.readAt = :now where n.id in :ids and n.userId = :userId and n.readAt is null")
    int markRead(@Param("userId") Long userId, @Param("ids") Collection<Long> ids, @Param("now") Instant now);

    /** Per member, how many of their notifications made before {@code before} are unread (removing old ones). */
    @Query("select n.userId, count(n) from Notification n where n.createdAt < :before and n.readAt is null group by n.userId")
    List<Object[]> countUnreadBefore(@Param("before") Instant before);

    @Modifying
    @Query("delete from Notification n where n.createdAt < :before")
    int deleteBefore(@Param("before") Instant before);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Notification n where n.userId = :userId")
    int deleteAllOf(@Param("userId") Long userId);

    /** Notifications of this type about these targets, as id, member, read time (index {@code idx_notifications_target}). */
    @Query("select n.id, n.userId, n.readAt from Notification n where n.type = :type and n.targetId in :targetIds "
            + "order by n.id")
    List<Object[]> findByTargets(@Param("type") NotificationType type, @Param("targetIds") Collection<Long> targetIds,
                                 Limit limit);

    /** Changes what the notifications of these types about this target say (index {@code idx_notifications_target}). */
    @Modifying(flushAutomatically = true)
    @Query("update Notification n set n.summary = :summary where n.type in :types and n.targetId = :targetId")
    int changeSummary(@Param("types") Collection<NotificationType> types, @Param("targetId") Long targetId,
                      @Param("summary") String summary);

    /** Marks these notifications read; what the caller has loaded stays loaded. */
    @Modifying(flushAutomatically = true)
    @Query("update Notification n set n.readAt = :now where n.id in :ids and n.readAt is null")
    int markReadByIds(@Param("ids") Collection<Long> ids, @Param("now") Instant now);

    @Modifying
    @Query("delete from Notification n where n.id in :ids")
    int deleteByIds(@Param("ids") Collection<Long> ids);

    long countByUserIdAndReadAtIsNullAndTypeIn(Long userId, Collection<NotificationType> types);

    boolean existsByUserIdAndTypeAndTargetIdAndSummary(Long userId, NotificationType type, Long targetId, String summary);
}
