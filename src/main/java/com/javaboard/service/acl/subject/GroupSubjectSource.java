package com.javaboard.service.acl.subject;

import com.javaboard.domain.member.UserGroup;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.member.UserGroupRepository;
import com.javaboard.security.acl.AclSubject;
import com.javaboard.service.member.ActiveGroups;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Member groups by code ({@code GROUP}): a member counts as their active groups; every group is a table row. */
@Component
@Order(30)
class GroupSubjectSource implements AclSubjectSource {

    private final UserGroupRepository groups;
    private final ActiveGroups activeGroups;

    GroupSubjectSource(UserGroupRepository groups, ActiveGroups activeGroups) {
        this.groups = groups;
        this.activeGroups = activeGroups;
    }

    @Override
    public AclSubjectType type() {
        return AclSubjectType.GROUP;
    }

    @Override
    public Set<AclSubject> subjectsOf(Long activeMemberId) {
        return activeMemberId == null ? Set.of() : activeGroups.of(activeMemberId).stream()
                .map(group -> AclSubject.group(group.code())).collect(Collectors.toSet());
    }

    @Override
    public Set<String> existingKeys(Collection<String> keys) {
        return keys.isEmpty() ? Set.of() : groups.findAllByCodeIn(keys).stream().map(UserGroup::getCode)
                .collect(Collectors.toSet());
    }

    @Override
    public Map<String, String> rows(Collection<String> keysWithRules) {
        var rows = new LinkedHashMap<String, String>();
        for (var group : groups.findAllByOrderBySortOrderAscIdAsc()) {
            rows.put(group.getCode(), Boolean.TRUE.equals(group.getIsActive()) ? group.getName() : group.getName() + " (비활성)");
        }
        return rows;
    }

    @Override
    public List<Long> membersOf(Collection<String> keys, int most) {
        return activeGroups.members(keys, most);
    }
}
