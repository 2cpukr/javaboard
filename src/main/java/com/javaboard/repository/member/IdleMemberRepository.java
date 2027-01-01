package com.javaboard.repository.member;

import com.javaboard.domain.member.User;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

/**
 * Members who stopped coming ({@code IdleMemberCleanup}), by id after {@code afterId}: active, no administrator of any
 * kind, here last before {@code before}. A writer has a post or a comment, deleted ones too. Blocked members are not active,
 * so they stay and cannot join again.
 */
public interface IdleMemberRepository extends Repository<User, Long> {

    String IDLE = "u.status = com.javaboard.domain.member.MemberStatus.ACTIVE and u.purgedAt is null and u.id > :afterId "
            + "and u.createdAt < :before and (u.lastLoginAt is null or u.lastLoginAt < :before) "
            + "and not exists (select 1 from AdminUser a where a.user = u) ";
    String WROTE = "(exists (select 1 from Article w where w.author = u) or exists (select 1 from ArticleComment c where c.author = u)) ";
    /** Never told, told before their last visit, or told so long ago that the date in the mail means nothing now. */
    String UNTOLD = "and (u.idleNoticedAt is null or u.idleNoticedAt < :staleBefore or u.idleNoticedAt <= u.lastLoginAt) ";
    String TOLD = "and u.idleNoticedAt >= :staleBefore and u.idleNoticedAt < :noticedBefore "
            + "and (u.lastLoginAt is null or u.lastLoginAt < u.idleNoticedAt) ";

    @Query("select u.id from User u where " + IDLE + UNTOLD + "and not " + WROTE + "order by u.id")
    List<Long> findUntoldSilent(@Param("before") Instant before, @Param("staleBefore") Instant staleBefore,
                                @Param("afterId") Long afterId, Limit limit);

    @Query("select u.id from User u where " + IDLE + UNTOLD + "and " + WROTE + "order by u.id")
    List<Long> findUntoldWriters(@Param("before") Instant before, @Param("staleBefore") Instant staleBefore,
                                 @Param("afterId") Long afterId, Limit limit);

    @Query("select u.id from User u where " + IDLE + TOLD + "and not " + WROTE + "order by u.id")
    List<Long> findDueSilent(@Param("before") Instant before, @Param("staleBefore") Instant staleBefore,
                             @Param("noticedBefore") Instant noticedBefore, @Param("afterId") Long afterId, Limit limit);

    @Query("select u.id from User u where " + IDLE + TOLD + "and " + WROTE + "order by u.id")
    List<Long> findDueWriters(@Param("before") Instant before, @Param("staleBefore") Instant staleBefore,
                              @Param("noticedBefore") Instant noticedBefore, @Param("afterId") Long afterId, Limit limit);

    /** What the notice needs of a member; {@code email} null when there is none. */
    record Told(String email, Long points) {
    }

    @Query("select new com.javaboard.repository.member.IdleMemberRepository$Told(p.email, u.points) from User u "
            + "left join UserProfile p on p.userId = u.id where u.id = :id")
    Told findTold(@Param("id") Long id);

    /** Marks the member as told, unless they came or another server told them meanwhile. A direct update: the account itself does not change. */
    @Modifying
    @Query("update User u set u.idleNoticedAt = :now where u.id = :id and u.status = com.javaboard.domain.member.MemberStatus.ACTIVE "
            + "and (u.lastLoginAt is null or u.lastLoginAt < :before) " + UNTOLD)
    int markTold(@Param("id") Long id, @Param("before") Instant before, @Param("staleBefore") Instant staleBefore, @Param("now") Instant now);
}
