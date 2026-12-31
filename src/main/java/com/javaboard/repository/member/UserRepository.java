package com.javaboard.repository.member;

import java.util.Collection;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;
import java.time.Instant;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByUsername(String username);

    /** When these members joined (number and time only). */
    @Query("select u.id as id, u.createdAt as createdAt from User u where u.id in :ids")
    List<Joined> findJoined(Collection<Long> ids);

    interface Joined {
        Long getId();

        Instant getCreatedAt();
    }

    /** Accounts made before public ids, which have none yet (filled at start-up). */
    @Query("select u.id from User u where u.publicId is null")
    List<Long> findIdsWithoutPublicId(Pageable page);

    /** The unread notification and message counts and when they were last counted again (UnreadCounters). */
    @Query("select u.unreadNotifications, u.unreadMessages, u.unreadSyncedAt from User u where u.id = :id")
    List<Object[]> findUnread(@Param("id") Long id);

    /** Adds {@code delta} to the unread notification count, never below 0. */
    @Modifying
    @Query("update User u set u.unreadNotifications = case when u.unreadNotifications + :delta < 0 then 0 "
            + "else u.unreadNotifications + :delta end where u.id = :id")
    int addUnreadNotifications(@Param("id") Long id, @Param("delta") int delta);

    /** Adds {@code delta} to the unread message count, never below 0. */
    @Modifying
    @Query("update User u set u.unreadMessages = case when u.unreadMessages + :delta < 0 then 0 "
            + "else u.unreadMessages + :delta end where u.id = :id")
    int addUnreadMessages(@Param("id") Long id, @Param("delta") int delta);

    /** Sets both unread counts from real counts. */
    @Modifying
    @Query("update User u set u.unreadNotifications = :notifications, u.unreadMessages = :messages, "
            + "u.unreadSyncedAt = :now where u.id = :id")
    int setUnread(@Param("id") Long id, @Param("notifications") int notifications, @Param("messages") int messages,
                  @Param("now") Instant now);

    /** The account with this public id. */
    /** The account's id for a typed username (a failed sign-in's account), without reading the row. */
    @Query("select u.id from User u where u.username = :username")
    Optional<Long> findIdByUsername(@Param("username") String username);

    @Query("select u.id from User u where u.publicId = :publicId")
    Optional<Long> findIdByPublicId(@Param("publicId") String publicId);

    /** Gives an account without one its public id. */
    @Modifying
    @Query("update User u set u.publicId = :publicId where u.id = :id and u.publicId is null")
    int assignPublicId(@Param("id") Long id, @Param("publicId") String publicId);

    /**
     * Replaces a moved member's old password hash ({@code {kind}...}) with the bcrypt hash of the same password on their
     * first sign-in (MigratedPasswordUpgrade). Only while the stored hash is still a moved one; same password, so the
     * account's {@code updated_at} stays.
     */
    @Modifying
    @Query("update User u set u.passwordHash = :hash where u.username = :username and u.passwordHash like '{%'")
    int updatePasswordHash(@Param("username") String username, @Param("hash") String hash);

    /** The user row locked for an OTP check, so two requests cannot both accept the same code. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findForOtp(@Param("id") Long id);

    /** Locks the account's row until the transaction ends ({@code MemberLookup.hold}). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u.id from User u where u.id = :id")
    Optional<Long> lockRow(@Param("id") Long id);

    /** The administrator who linked this GitHub account (V97), if any. */
    Optional<User> findByGithubId(Long githubId);

    boolean existsByUsername(String username);

    /** Only the member's points (shown on every site page while the point system is on). */
    @Query("select u.points from User u where u.id = :id")
    Optional<Long> findPointsById(@Param("id") Long id);

    /** Only the points of several members, as {id, points} rows (gone members are left out). */
    @Query("select u.id, u.points from User u where u.id in :ids")
    List<Object[]> findPointsByIds(@Param("ids") java.util.Collection<Long> ids);

    /** {@code [createdAt, memberLevel, points]} only (whether a member may block, outside a page's request). */
    @Query("select u.createdAt, u.memberLevel, u.points from User u where u.id = :id")
    List<Object[]> findStandingById(@Param("id") Long id);

    /** {@code [id, when the account was made]}. */
    @Query("select u.id, u.createdAt from User u where u.id in :ids")
    List<Object[]> findCreatedAtOf(@Param("ids") Collection<Long> ids);

    /** Only when the account was made (how long a member has been one, e.g. before reporting). */
    @Query("select u.createdAt from User u where u.id = :id")
    Optional<Instant> findCreatedAtById(@Param("id") Long id);

    /** Usernames by id ({@code [id, username]} rows), for lists that show who acted without the rest of the account. */
    @Query("select u.id, u.username from User u where u.id in :ids")
    List<Object[]> findUsernames(@Param("ids") Collection<Long> ids);

    /** Only the password hash ({@code ""} while the account has none), for the per-request session check. */
    @Query("select coalesce(u.passwordHash, '') from User u where u.id = :id")
    Optional<String> findPasswordHashById(@Param("id") Long id);

    /**
     * The password hash and active administrator id while the user may still sign in (ACTIVE); empty once blocked,
     * withdrawn or deleted. One query for both the session check and the administrator check of a request, and for
     * what every page shows of the row (points, unread counts).
     */
    default Optional<SessionAccount> findActiveSessionAccount(Long id) {
        return findSessionAccount(id, MemberStatus.ACTIVE, AdminRole.ALL);
    }

    /** See {@link #findActiveSessionAccount}: the user in {@code status}, with an active admin row in {@code adminRoles}. */
    @Query("select new com.javaboard.repository.member.SessionAccount(coalesce(u.passwordHash, ''), a.id, u.memberLevel, "
            + "u.username, p.nickname, case when u.totpEnabled = true then true else false end, case when u.githubId is not null then true else false end, "
            + "a.adminRole, u.points, u.unreadNotifications, u.unreadMessages, u.unreadSyncedAt, p.iconFile, "
            + "case when p.oneAdsense = true then true else false end, p.myBoards, p.myBoardsShape, case when a.menuGranter = true then true else false end) from User u "
            + "left join AdminUser a on a.user = u and a.isActive = true and a.adminRole in :adminRoles "
            + "left join UserProfile p on p.userId = u.id "
            + "where u.id = :id and u.status = :status")
    Optional<SessionAccount> findSessionAccount(@Param("id") Long id, @Param("status") MemberStatus status,
                                                @Param("adminRoles") Collection<AdminRole> adminRoles);

    /**
     * Users the member screens manage (no {@code admin_users} row, or a dismissed appointee, {@code AdminUser.managedAsMember}) and whose status is not the given one; only the
     * page's rows (the admin list counts them apart, see {@link #countMembersWithStatusNot}).
     */
    @Query("select u from User u where u.status <> :status and not exists (select 1 from AdminUser a where a.user = u and (a.isActive = true or a.appointed = false))")
    Slice<User> findMembersWithStatusNot(@Param("status") MemberStatus status, Pageable pageable);

    @Query("select count(u) from User u where u.status <> :status and not exists (select 1 from AdminUser a where a.user = u and (a.isActive = true or a.appointed = false))")
    long countMembersWithStatusNot(@Param("status") MemberStatus status);

    /**
     * Users the member screens manage (no {@code admin_users} row, or a dismissed appointee, {@code AdminUser.managedAsMember}) and have the given status, purged former members
     * left out; the page's rows only.
     */
    @Query("select u from User u where u.status = :status and u.purgedAt is null "
            + "and not exists (select 1 from AdminUser a where a.user = u and (a.isActive = true or a.appointed = false))")
    Slice<User> findMembersWithStatus(@Param("status") MemberStatus status, Pageable pageable);

    @Query("select count(u) from User u where u.status = :status and u.purgedAt is null "
            + "and not exists (select 1 from AdminUser a where a.user = u and (a.isActive = true or a.appointed = false))")
    long countMembersWithStatus(@Param("status") MemberStatus status);

    /**
     * Withdrawn members (not administrators) not yet purged who withdrew before {@code before}, oldest first, after the
     * member ({@code afterAt}, {@code afterId}) in that order, so one run moves past members it could not purge.
     */
    @Query("select new com.javaboard.repository.member.PurgeDue(u.id, u.withdrawnAt) from User u "
            + "where u.status = com.javaboard.domain.member.MemberStatus.WITHDRAWN "
            + "and u.purgedAt is null and u.withdrawnAt < :before "
            + "and (u.withdrawnAt > :afterAt or (u.withdrawnAt = :afterAt and u.id > :afterId)) "
            + "and not exists (select 1 from AdminUser a where a.user = u and (a.isActive = true or a.appointed = false)) order by u.withdrawnAt, u.id")
    List<PurgeDue> findPurgeDue(@Param("before") Instant before, @Param("afterAt") Instant afterAt,
                                @Param("afterId") Long afterId, Pageable pageable);

    /**
     * Active members (not administrators) whose sign-up still waits for its email to be verified ({@code signup_pending},
     * at level 1) and who joined before {@code before}, after {@code afterId}, by id: sign-ups that were never finished.
     * A member who joined without that wait and came to level 1 later is not one of them.
     */
    @Query("select u.id from User u, UserProfile p where p.user = u "
            + "and u.status = com.javaboard.domain.member.MemberStatus.ACTIVE and u.purgedAt is null "
            + "and u.signupPending = true and u.memberLevel = 1 and p.email is not null and p.emailVerified = false and p.emailVerifiedAt is null "
            + "and u.createdAt < :before and u.id > :afterId "
            + "and not exists (select 1 from AdminUser a where a.user = u) order by u.id")
    List<Long> findUnverifiedSince(@Param("before") Instant before, @Param("afterId") Long afterId, Pageable pageable);

    /**
     * Ids of ACTIVE members after {@code afterId}, by id (keyset paging, ids only): everyone a site notice reaches.
     * Super administrators are not members; other administrators are.
     */
    @Query("select u.id from User u where u.status = com.javaboard.domain.member.MemberStatus.ACTIVE "
            + "and u.purgedAt is null and u.id > :afterId and not exists (select 1 from AdminUser a where a.user = u "
            + "and a.adminRole = com.javaboard.domain.security.AdminRole.SUPER_ADMIN) order by u.id")
    List<Long> findActiveMemberIdsAfter(@Param("afterId") Long afterId, Pageable pageable);

    /** How many {@link #findActiveMemberIdsAfter} goes through at {@code level} or above (0: all) and in the active group (0: all). */
    @Query("select count(u) from User u where u.status = com.javaboard.domain.member.MemberStatus.ACTIVE "
            + "and u.purgedAt is null and u.memberLevel >= :level and not exists (select 1 from AdminUser a where a.user = u "
            + "and a.adminRole = com.javaboard.domain.security.AdminRole.SUPER_ADMIN) "
            + "and (:groupId = 0L or exists (select 1 from UserGroupMember m where m.user = u and m.group.id = :groupId "
            + "and m.group.isActive = true))")
    long countActiveMembers(@Param("level") int level, @Param("groupId") long groupId);

    /** Like {@link #findMembersWithStatusNot}, only members at this level. */
    @Query("select u from User u where u.status <> :status and u.memberLevel = :level "
            + "and not exists (select 1 from AdminUser a where a.user = u and (a.isActive = true or a.appointed = false))")
    Slice<User> findMembersWithStatusNotAndLevel(@Param("status") MemberStatus status, @Param("level") int level,
                                                 Pageable pageable);

    @Query("select count(u) from User u where u.status <> :status and u.memberLevel = :level "
            + "and not exists (select 1 from AdminUser a where a.user = u and (a.isActive = true or a.appointed = false))")
    long countMembersWithStatusNotAndLevel(@Param("status") MemberStatus status, @Param("level") int level);

    /** How many members (not administrators, withdrawn ones included) are at each level: level, count. */
    @Query("select u.memberLevel, count(u) from User u where not exists (select 1 from AdminUser a where a.user = u and (a.isActive = true or a.appointed = false)) "
            + "group by u.memberLevel")
    List<Object[]> countMembersByLevel();

    /** How many members (not administrators, withdrawn ones included) are at {@code from} or above but not at {@code to}. */
    @Query("select count(u) from User u where u.memberLevel >= :from and u.memberLevel <> :to "
            + "and not exists (select 1 from AdminUser a where a.user = u and (a.isActive = true or a.appointed = false))")
    long countMembersToMove(@Param("from") int from, @Param("to") int to);

    @Query("select count(u) from User u where u.memberLevel = :level and u.status = :status "
            + "and not exists (select 1 from AdminUser a where a.user = u and (a.isActive = true or a.appointed = false))")
    long countByMemberLevelAndStatus(@Param("level") int level, @Param("status") MemberStatus status);

    /** Of these members, those at {@code level} or above (marketing audiences). */
    @Query("select u.id from User u where u.id in :ids and u.memberLevel >= :level")
    List<Long> findIdsAtLevel(@Param("ids") Collection<Long> ids, @Param("level") int level);

    /** Of these users, the ACTIVE ones at level 2 or above, by id. */
    @Query("select u.id from User u where u.id in :ids "
            + "and u.status = com.javaboard.domain.member.MemberStatus.ACTIVE and u.memberLevel >= 2 order by u.id")
    List<Long> findActiveIds(@Param("ids") Collection<Long> ids, Limit limit);

    /**
     * The member's id unless they are in {@code status}, with the row share-locked until the transaction ends: a withdrawal or purge running
     * at the same time waits (or is waited for), so nothing is written for a member it just made gone.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select u.id from User u where u.id = :id and u.status <> :status")
    Optional<Long> lockIdWithoutStatus(@Param("id") Long id, @Param("status") MemberStatus status);
}
