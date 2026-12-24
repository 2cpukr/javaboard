package com.javaboard.repository.member;

import com.javaboard.domain.member.MemberLevelBefore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

/** Members' levels before the latest change of many at once; every member is moved and moved back in the database. */
public interface MemberLevelBeforeRepository extends JpaRepository<MemberLevelBefore, Long> {

    String NOT_ADMINISTRATOR = "not exists (select 1 from AdminUser a where a.user = u and (a.isActive = true or a.appointed = false))";
    /** The member is still at the level the change gave them. */
    String STILL_THERE = "exists (select 1 from MemberLevelBefore b where b.userId = u.id and b.newLevel = u.memberLevel)";

    /** Notes the members (not administrators, withdrawn ones included) at {@code from} to {@code through}, but not at {@code to}. */
    @Modifying
    @Query("insert into MemberLevelBefore (userId, oldLevel, newLevel, signupPending, emailChangePending) "
            + "select u.id, u.memberLevel, cast(:to as integer), u.signupPending, u.emailChangePending from User u "
            + "where u.memberLevel between :from and :through and u.memberLevel <> :to and " + NOT_ADMINISTRATOR)
    int note(@Param("from") int from, @Param("through") int through, @Param("to") int to);

    /** Moves the members noted for {@code to} there; like any level an administrator sets, it ends the wait for an email. */
    @Modifying
    @Query("update User u set u.memberLevel = :to, u.signupPending = false, u.emailChangePending = false, u.updatedAt = :now "
            + "where exists (select 1 from MemberLevelBefore b where b.userId = u.id and b.newLevel = :to and b.oldLevel = u.memberLevel)")
    int moveNoted(@Param("to") int to, @Param("now") Instant now);

    /** How many noted members moving back would change. */
    @Query("select count(u) from User u where " + STILL_THERE + " and " + NOT_ADMINISTRATOR)
    long countMovable();

    /** A member who waited for an email verification and verified it since has nothing to wait for: level {@code verified}. */
    @Modifying
    @Query("update MemberLevelBefore b set b.oldLevel = :verified, b.signupPending = false, b.emailChangePending = false "
            + "where (b.signupPending = true or b.emailChangePending = true) "
            + "and exists (select 1 from UserProfile p where p.userId = b.userId and p.emailVerified = true)")
    void endFinishedWaits(@Param("verified") int verified);

    /** Moves the noted members who are still where the change put them back to where they were. */
    @Modifying
    @Query("update User u set u.memberLevel = (select b.oldLevel from MemberLevelBefore b where b.userId = u.id), "
            + "u.signupPending = (select b.signupPending from MemberLevelBefore b where b.userId = u.id), "
            + "u.emailChangePending = (select b.emailChangePending from MemberLevelBefore b where b.userId = u.id), "
            + "u.updatedAt = :now where " + STILL_THERE + " and " + NOT_ADMINISTRATOR)
    int moveBack(@Param("now") Instant now);

    @Modifying
    @Query("delete from MemberLevelBefore b where b.userId = :id")
    void forget(@Param("id") Long userId);
}
