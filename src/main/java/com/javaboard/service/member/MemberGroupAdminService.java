package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.UserGroup;
import com.javaboard.dto.common.MoveDirection;
import com.javaboard.dto.member.MemberGroupAdminView;
import com.javaboard.dto.member.MemberGroupCreateRequest;
import com.javaboard.dto.member.MemberGroupUpdateRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.member.UserGroupMemberRepository;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Member group definitions ({@code user_groups}), managed by any administrator. The code is fixed once created;
 * the name, description and active flag can change. A group can be deleted only while no member holds it;
 * deactivating keeps existing memberships but stops new assignments. Deleting also removes the ACL rules that name
 * the group. Every change is audited in the same transaction.
 */
@Service
public class MemberGroupAdminService {


    private final UserGroupRepository groupRepository;
    private final UserGroupMemberRepository membershipRepository;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final ApplicationEventPublisher events;
    private final DisplayTime displayTime;

    public MemberGroupAdminService(UserGroupRepository groupRepository, UserGroupMemberRepository membershipRepository,
                                   CurrentAdmin currentAdmin, AuditRecorder auditRecorder,
                                   ApplicationEventPublisher events, DisplayTime displayTime) {
        this.groupRepository = groupRepository;
        this.membershipRepository = membershipRepository;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.events = events;
        this.displayTime = displayTime;
    }

    /** All groups, active or not, oldest first, with their member counts. */
    @Transactional(readOnly = true)
    public List<MemberGroupAdminView> findAll() {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : membershipRepository.countMembersByGroup()) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return groupRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(group -> toView(group, counts.getOrDefault(group.getId(), 0L))).toList();
    }

    @Transactional
    public MemberGroupAdminView create(MemberGroupCreateRequest request) {
        currentAdmin.require();
        if (groupRepository.existsByCode(request.code())) {
            throw new BusinessException(HttpStatus.CONFLICT, "이미 사용 중인 그룹 코드입니다.");
        }
        if (groupRepository.existsByName(request.name())) {
            throw new BusinessException(HttpStatus.CONFLICT, "이미 사용 중인 그룹 이름입니다.");
        }
        var created = new UserGroup(request.code(), request.name(), request.description());
        created.setSortOrder(groupRepository.findAllByOrderBySortOrderAscIdAsc().stream()
                .mapToInt(UserGroup::getSortOrder).max().orElse(-1) + 1);
        var group = groupRepository.save(created);
        auditRecorder.recordAdminAction(AuditAction.GROUP_CREATE, String.valueOf(group.getId()));
        return toView(group, 0);
    }

    @Transactional
    public MemberGroupAdminView update(Long groupId, MemberGroupUpdateRequest request) {
        currentAdmin.require();
        var group = find(groupId);
        if (groupRepository.existsByNameAndIdNot(request.name(), groupId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "이미 사용 중인 그룹 이름입니다.");
        }
        group.setName(request.name());
        group.setDescription(request.description());
        group.setIsActive(request.active());
        auditRecorder.recordAdminAction(AuditAction.GROUP_UPDATE, String.valueOf(group.getId()));
        return toView(group, memberCount(groupId));
    }

    /** Moves a group one place up or down in the lists (회원그룹 관리 ▲▼); false when it is already at that end. */
    @Transactional
    public boolean move(Long groupId, MoveDirection direction) {
        currentAdmin.require();
        var group = find(groupId);
        boolean moved = direction.move(groupRepository.findAllByOrderBySortOrderAscIdAsc(), group, UserGroup::setSortOrder);
        if (moved) {
            auditRecorder.recordAdminAction(AuditAction.GROUP_PLACE, String.valueOf(groupId));
        }
        return moved;
    }

    @Transactional
    public void delete(Long groupId) {
        currentAdmin.require();
        var group = find(groupId);
        if (membershipRepository.existsByGroup_Id(groupId)) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "소속 회원이 있는 그룹은 삭제할 수 없습니다. 회원에게서 그룹을 먼저 빼거나 비활성으로 바꾸세요.");
        }
        // What names the group by code (e.g. permission rules) goes with it; codes can be registered again later.
        events.publishEvent(new MemberGroupDeletedEvent(group.getCode()));
        groupRepository.delete(group);
        auditRecorder.recordAdminAction(AuditAction.GROUP_DELETE, String.valueOf(groupId));
    }

    private UserGroup find(Long groupId) {
        return groupRepository.findById(groupId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "회원그룹을 찾을 수 없습니다."));
    }

    private long memberCount(Long groupId) {
        return membershipRepository.countMembersByGroup().stream()
                .filter(row -> groupId.equals(row[0])).mapToLong(row -> (Long) row[1]).findFirst().orElse(0L);
    }

    private MemberGroupAdminView toView(UserGroup group, long memberCount) {
        return new MemberGroupAdminView(group.getId(), group.getCode(), group.getName(), group.getDescription(),
                Boolean.TRUE.equals(group.getIsActive()), memberCount,
                displayTime.format(group.getCreatedAt()));
    }
}
