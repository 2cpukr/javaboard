package com.javaboard.service.acl;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.User;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.security.CheckedAccount;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.RequestMemo;
import com.javaboard.security.acl.AclDecision;
import com.javaboard.security.acl.AclSubject;
import com.javaboard.service.acl.subject.AclSubjectSource;
import com.javaboard.service.acl.subject.AclSubjectSources;
import com.javaboard.service.member.level.MemberLevels;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Whether the person making a request may do something to a member resource (a board group, a board, a file...),
 * from the rules in {@code acl_policies}. Who they are comes from the {@link AclSubjectSource} beans: level 1
 * (everyone), and when signed in as an active member at level 2 or above also their levels, themselves and their
 * active groups; level-1 members and administrator sessions count as visitors only, as on {@code /my/**} (on boards {@code BoardAccess} gives a top
 * administrator every permission, and other administrators their member account's). An unknown resource type is a programming error and fails. A resource with no rules at all inherits its parent's
 * ({@link AclResourceType#parentOf}, e.g. BOARD from BOARD_GROUP); once it has any rule, its own rules alone decide
 * every action, so an action left unchecked on its permission table is denied rather than taken from the parent.
 * With no rules anywhere up the chain the answer is no. Rules are read through {@link AclRuleStore}, which keeps them
 * in memory.
 */
@Service
public class MemberAclService {

    /** Parent links followed at most (guards against a loop in the resource types). */
    static final int MAX_DEPTH = 8;

    private final AclRuleStore rules;
    private final AclResourceTypes resourceTypes;
    private final AclSubjectSources subjects;
    private final MemberRecords users;

    public MemberAclService(AclRuleStore rules, AclResourceTypes resourceTypes, AclSubjectSources subjects,
                            MemberRecords users) {
        this.rules = rules;
        this.resourceTypes = resourceTypes;
        this.subjects = subjects;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public boolean hasPermission(Authentication authentication, String resourceType, String resourceKey,
                                 AclPermission permission) {
        return allowedKeys(authentication, resourceType, List.of(resourceKey), permission).contains(resourceKey);
    }

    /**
     * Everything the request may do on one resource (e.g. which buttons a board page shows): one rules query per
     * inheritance level for all of its kind's permissions, instead of one check per permission.
     */
    @Transactional(readOnly = true)
    public Set<AclPermission> permissionsOn(Authentication authentication, String resourceType, String resourceKey) {
        return permissionsOf(subjectsOf(authentication), resourceType, resourceKey);
    }

    /**
     * What a member may do on one resource by their own rules, whether or not they are signed in, also when they hold
     * an administrator account: e.g. what an administrator may do on a board.
     */
    @Transactional(readOnly = true)
    public Set<AclPermission> permissionsOfMember(Long userId, String resourceType, String resourceKey) {
        return permissionsOf(subjectsOfMember(userId), resourceType, resourceKey);
    }

    /**
     * The lowest member level (1: everyone, visitors too) from which this may be done by the rules about levels, up to
     * {@code highest}; empty when only chosen members or groups may. For telling a member who will see something.
     */
    @Transactional(readOnly = true)
    public OptionalInt lowestLevel(String resourceType, String resourceKey, AclPermission permission, int highest) {
        var subjects = new HashSet<AclSubject>();
        for (int level = MemberLevels.VISITOR; level <= highest; level++) {
            subjects.add(AclSubject.level(level));
            if (permissionsOf(subjects, resourceType, resourceKey).contains(permission)) {
                return OptionalInt.of(level);
            }
        }
        return OptionalInt.empty();
    }

    private Set<AclPermission> permissionsOf(Set<AclSubject> subjects, String resourceType, String resourceKey) {
        var deciding = decidingRules(resourceType, resourceKey);
        var granted = EnumSet.noneOf(AclPermission.class);
        for (var permission : resourceTypes.find(resourceType).orElseThrow().permissions()) {
            if (AclDecision.allows(deciding.stream().filter(rule -> rule.getAction() == permission).toList(), subjects)) {
                granted.add(permission);
            }
        }
        return granted;
    }

    /** The rules that decide on a resource: its own, or while it has none its parent's; empty with none up the chain. */
    List<AclPolicy> decidingRules(String resourceType, String resourceKey) {
        requireType(resourceType);
        var resource = new AclResourceRef(resourceType, resourceKey);
        for (int depth = 0; resource != null && depth < MAX_DEPTH; depth++) {
            var own = rules.rulesOf(resource);
            if (!own.isEmpty()) {
                return own;
            }
            resource = resourceTypes.parentsOf(List.of(resource)).get(resource);
        }
        return List.of();
    }

    /**
     * Which of the given resources of one kind the request may act on (e.g. the boards of a list page): one rules
     * query per kind and inheritance level, however many keys. Pass a page's keys, not a whole table's.
     */
    @Transactional(readOnly = true)
    public Set<String> allowedKeys(Authentication authentication, String resourceType, Collection<String> resourceKeys,
                                   AclPermission permission) {
        return allowedKeys(subjectsOf(authentication), resourceType, resourceKeys, permission);
    }

    /** {@link #allowedKeys} by a member's own rules, as {@link #permissionsOfMember}. */
    @Transactional(readOnly = true)
    public Set<String> allowedKeysOfMember(Long userId, String resourceType, Collection<String> resourceKeys,
                                           AclPermission permission) {
        return allowedKeys(subjectsOfMember(userId), resourceType, resourceKeys, permission);
    }

    /** {@link #allowedKeys} for any member of this level, by the rules about levels alone, whoever asks. */
    @Transactional(readOnly = true)
    public Set<String> allowedKeysOfLevel(int level, String resourceType, Collection<String> resourceKeys, AclPermission permission) {
        return allowedKeys(IntStream.rangeClosed(MemberLevels.VISITOR, level).mapToObj(AclSubject::level).collect(Collectors.toSet()),
                resourceType, resourceKeys, permission);
    }

    private Set<String> allowedKeys(Set<AclSubject> subjects, String resourceType, Collection<String> resourceKeys,
                                    AclPermission permission) {
        requireType(resourceType);
        var allowed = new HashSet<String>();
        // Each asked key with the resource whose rules decide it: itself, then its parent while it has no rules.
        Map<String, AclResourceRef> pending = new LinkedHashMap<>();
        for (var key : resourceKeys) {
            pending.put(key, new AclResourceRef(resourceType, key));
        }
        for (int depth = 0; !pending.isEmpty() && depth < MAX_DEPTH; depth++) {
            pending = parentsOf(decide(pending, subjects, permission, allowed));
        }
        return allowed;
    }

    /** Decides the keys whose resource has rules (adding the allowed ones to {@code allowed}); returns the others. */
    private Map<String, AclResourceRef> decide(Map<String, AclResourceRef> pending, Set<AclSubject> subjects,
                                               AclPermission permission, Set<String> allowed) {
        var found = rules.rulesOn(pending.values());
        var undecided = new LinkedHashMap<String, AclResourceRef>();
        pending.forEach((key, resource) -> {
            var own = found.get(resource);
            if (own == null) {
                undecided.put(key, resource);
            } else if (AclDecision.allows(own.stream().filter(rule -> rule.getAction() == permission).toList(), subjects)) {
                allowed.add(key);
            }
        });
        return undecided;
    }

    /** The same keys, each with its resource's parent; keys whose resource has no parent are dropped (denied). */
    private Map<String, AclResourceRef> parentsOf(Map<String, AclResourceRef> undecided) {
        var parents = resourceTypes.parentsOf(undecided.values());
        var next = new LinkedHashMap<String, AclResourceRef>();
        undecided.forEach((key, resource) -> {
            var parent = parents.get(resource);
            if (parent != null) {
                next.put(key, parent);
            }
        });
        return next;
    }

    /** Fails for a type no {@link AclResourceType} bean declares (a typo in code), including null. */
    public void requireType(String resourceType) {
        if (resourceTypes.find(resourceType).isEmpty()) {
            throw new IllegalArgumentException("Unknown ACL resource type: " + resourceType);
        }
    }

    /**
     * Who the request counts as, from every {@link AclSubjectSource}: level 1 (everyone), plus the member's own
     * subjects (their levels, themselves, their groups...) when signed in as an active member at level 2 or above (not
     * as an administrator); level-1 members are treated as visitors. Worked out once per request.
     */
    @Transactional(readOnly = true)
    public Set<AclSubject> subjectsOf(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof DatabaseUserPrincipal principal)
                || principal.getAdminUserId() != null) {
            return subjects.subjectsOf(null);
        }
        var userId = principal.getUserId();
        return RequestMemo.get(MemberAclService.class.getName() + ".subjects." + userId, () -> subjectsOfMember(userId));
    }

    /**
     * Who a member counts as when signed in: their own subjects while ACTIVE at level 2 or above, otherwise a
     * visitor's (level 1 only). Also for the permission overview's "대상별 보기".
     */
    @Transactional(readOnly = true)
    public Set<AclSubject> subjectsOfMember(Long userId) {
        var level = CheckedAccount.of(userId).map(CheckedAccount::memberLevel)
                .or(() -> users.find(userId).filter(user -> user.getStatus() == MemberStatus.ACTIVE)
                        .map(User::getMemberLevel));
        return subjects.subjectsOf(level.filter(found -> found > MemberLevels.VISITOR).isPresent() ? userId : null);
    }

}
