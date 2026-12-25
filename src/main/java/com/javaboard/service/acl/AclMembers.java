package com.javaboard.service.acl;

import com.javaboard.domain.security.AclEffect;
import com.javaboard.domain.security.AclPermission;
import com.javaboard.security.acl.AclDecision;
import com.javaboard.security.acl.AclSubject;
import com.javaboard.service.acl.subject.AclSubjectSources;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * The members a resource's rules let do something by name or as a member group, to tell them about it (a board's
 * managers of a new report). Rules about a level are left out: a level can be every member.
 */
@Component
public class AclMembers {

    private final MemberAclService acl;
    private final AclSubjectSources subjects;

    public AclMembers(MemberAclService acl, AclSubjectSources subjects) {
        this.acl = acl;
        this.subjects = subjects;
    }

    /**
     * At most {@code most} active members who may do it once every rule is weighed, those named themselves before a
     * group's: one query for the names and one for the groups, more only when a rule refuses someone.
     */
    @Transactional(readOnly = true)
    public List<Long> allowed(String resourceType, String resourceKey, AclPermission permission, int most) {
        var rules = acl.decidingRules(resourceType, resourceKey).stream()
                .filter(rule -> rule.getAction() == permission).toList();
        var allowing = rules.stream().filter(rule -> rule.getEffect() == AclEffect.ALLOW).map(AclSubject::of).toList();
        var found = subjects.membersOf(allowing, most);
        return allowing.size() == rules.size() ? found : found.stream()
                .filter(member -> AclDecision.allows(rules, acl.subjectsOfMember(member))).toList();
    }
}
