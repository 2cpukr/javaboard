package com.javaboard.service.acl.subject;

import com.javaboard.security.CheckedAccount;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.security.acl.AclSubject;
import com.javaboard.service.member.level.MemberLevels;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Member levels ({@code LEVEL}, key n = "level n and above"): a member at level L counts as LEVEL 1 to L; visitors,
 * level-1 members (passed as visitors) and administrator sessions count as LEVEL 1 only. Every level in use is a row.
 */
@Component
@Order(10)
class LevelSubjectSource implements AclSubjectSource {

    private final UserRepository users;
    private final MemberLevels levels;

    LevelSubjectSource(UserRepository users, MemberLevels levels) {
        this.users = users;
        this.levels = levels;
    }

    @Override
    public AclSubjectType type() {
        return AclSubjectType.LEVEL;
    }

    @Override
    public Set<AclSubject> subjectsOf(Long activeMemberId) {
        int level = activeMemberId == null ? MemberLevels.VISITOR : CheckedAccount.of(activeMemberId)
                .map(CheckedAccount::memberLevel)
                .or(() -> users.findById(activeMemberId).map(user -> user.getMemberLevel()))
                .orElse(MemberLevels.VISITOR);
        return IntStream.rangeClosed(MemberLevels.VISITOR, level).mapToObj(AclSubject::level).collect(Collectors.toSet());
    }

    @Override
    public Set<String> existingKeys(Collection<String> keys) {
        int highest = levels.highest();
        return keys.stream().filter(key -> IntStream.rangeClosed(MemberLevels.VISITOR, highest)
                .anyMatch(level -> String.valueOf(level).equals(key))).collect(Collectors.toSet());
    }

    @Override
    public Map<String, String> rows(Collection<String> keysWithRules) {
        var rows = new LinkedHashMap<String, String>();
        for (var level : levels.all()) {
            rows.put(String.valueOf(level.level()), level.name());
        }
        return rows;
    }
}
