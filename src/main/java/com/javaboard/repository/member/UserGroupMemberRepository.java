package com.javaboard.repository.member;

import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.domain.member.UserGroupMemberId;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface UserGroupMemberRepository extends JpaRepository<UserGroupMember, UserGroupMemberId> {

    /** Memberships of the given users with their groups loaded, in group order. */
    @EntityGraph(attributePaths = "group")
    List<UserGroupMember> findAllByUser_IdInOrderByGroup_IdAsc(Collection<Long> userIds);

    boolean existsByGroup_Id(Long groupId);

    /** The active groups a member belongs to, by id (the page header and access rules about groups). */
    @Query("select g from UserGroupMember m join m.group g where m.user.id = :userId and g.isActive = true order by g.sortOrder, g.id")
    List<UserGroup> findActiveGroups(Long userId);

    /** Rows of {group id, member count} for groups that have members. */
    @Query("select m.group.id, count(m) from UserGroupMember m group by m.group.id")
    List<Object[]> countMembersByGroup();

    /** Of these members, those in the group while it is active (marketing audiences). */
    @Query("select m.user.id from UserGroupMember m where m.group.id = :groupId and m.group.isActive = true "
            + "and m.user.id in :ids")
    List<Long> findIdsInGroup(@Param("ids") Collection<Long> ids, @Param("groupId") Long groupId);

    /** The ACTIVE members at level 2 or above of the active groups with these codes, by id. */
    @Query("select distinct u.id from UserGroupMember m join m.user u where m.group.code in :codes "
            + "and m.group.isActive = true and u.status = com.javaboard.domain.member.MemberStatus.ACTIVE "
            + "and u.memberLevel >= 2 order by u.id")
    List<Long> findActiveMemberIds(@Param("codes") Collection<String> codes, Limit limit);
}
