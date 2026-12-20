package com.javaboard.service.acl.subject;

import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.security.acl.AclSubject;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** One member by id ({@code USER}): shown as a table row only once they have a rule on the resource. */
@Component
@Order(40)
class UserSubjectSource implements AclSubjectSource {

    private final MemberRecords users;

    UserSubjectSource(MemberRecords users) {
        this.users = users;
    }

    @Override
    public AclSubjectType type() {
        return AclSubjectType.USER;
    }

    @Override
    public Set<AclSubject> subjectsOf(Long activeMemberId) {
        return activeMemberId == null ? Set.of() : Set.of(AclSubject.user(activeMemberId));
    }

    @Override
    public Set<String> existingKeys(Collection<String> keys) {
        return usernames(keys).keySet();
    }

    @Override
    public Map<String, String> rows(Collection<String> keysWithRules) {
        var names = usernames(keysWithRules);
        var rows = new LinkedHashMap<String, String>();
        keysWithRules.forEach(key -> rows.put(key, names.getOrDefault(key, "#" + key)));
        return rows;
    }

    /** Usernames of the existing members among the keys (member ids), by key; one query. */
    private Map<String, String> usernames(Collection<String> keys) {
        var ids = keys.stream().filter(UserSubjectSource::isId).map(Long::valueOf).collect(Collectors.toSet());
        return users.usernames(ids).entrySet().stream()
                .collect(Collectors.toMap(entry -> String.valueOf(entry.getKey()), Map.Entry::getValue));
    }

    private static boolean isId(String key) {
        return !key.isEmpty() && key.length() < 19 && key.chars().allMatch(Character::isDigit);
    }
}
