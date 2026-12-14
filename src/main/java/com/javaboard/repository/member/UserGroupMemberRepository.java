package com.javaboard.repository.member;

import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.domain.member.UserGroupMemberId;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface UserGroupMemberRepository extends JpaRepository<UserGroupMember, UserGroupMemberId> {

    /** Memberships of the given users with their groups loaded, in group order. */
    @EntityGraph(attributePaths = "group")
    List<UserGroupMember> findAllByUser_IdInOrderByGroup_IdAsc(Collection<Long> userIds);

    boolean existsByGroup_Id(Long groupId);

    /** The active groups a member belongs to, by id (the page header and access rules about groups). */
    @Query("select g from UserGroupMember m join m.group g where m.user.id = :userId and g.isActive = true order by g.id")
    List<UserGroup> findActiveGroups(Long userId);

    /** Rows of {group id, member count} for groups that have members. */
    @Query("select m.group.id, count(m) from UserGroupMember m group by m.group.id")
    List<Object[]> countMembersByGroup();
}
