package com.javaboard.service.acl;

import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.service.member.MemberDataCleaner;
import com.javaboard.service.member.MemberGroupDeletedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Rules about subjects that are gone go with them: a purged member's ({@code USER}) and a deleted group's
 * ({@code GROUP}), in the same transaction. The member module only announces; this module knows its rules.
 */
@Component
public class AclSubjectCleaner implements MemberDataCleaner {

    private final AclRuleStore ruleStore;

    public AclSubjectCleaner(AclRuleStore ruleStore) {
        this.ruleStore = ruleStore;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(AclPolicy.class);
    }

    @Override
    public void clean(Long userId) {
        ruleStore.deleteBySubject(AclSubjectType.USER, String.valueOf(userId));
    }

    @EventListener
    public void onGroupDeleted(MemberGroupDeletedEvent event) {
        ruleStore.deleteBySubject(AclSubjectType.GROUP, event.code());
    }
}
