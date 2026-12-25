package com.javaboard.service.acl.subject;

import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.security.acl.AclSubject;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One kind of subject that member resources can be granted to (everyone, all members, a group, one member...).
 * Each kind is a bean; {@link AclSubjectSources} collects them in {@link org.springframework.core.annotation.Order}
 * order, which is also the order of the permission table's rows. A new kind needs an {@link AclSubjectType} constant
 * (how it is stored) and one of these beans; nothing else changes.
 */
public interface AclSubjectSource {

    /** The {@code acl_policies.subject_type} this source answers for. */
    AclSubjectType type();

    /**
     * The subjects of this kind the requester counts as. {@code activeMemberId} is the signed-in member when they
     * are ACTIVE, or null for visitors, blocked or withdrawn members and administrators.
     */
    Set<AclSubject> subjectsOf(Long activeMemberId);

    /** Which of the keys name a subject that exists (grants to others are refused); one query for all. */
    Set<String> existingKeys(Collection<String> keys);

    /**
     * The permission table's rows of this kind, key → label, in display order: the subjects always shown plus those
     * among {@code keysWithRules} (keys that have rules on the resource).
     */
    Map<String, String> rows(Collection<String> keysWithRules);

    /**
     * The members these keys stand for who can hold a permission (ACTIVE, level 2 or above), at most {@code most}, to
     * tell them about the resource; one query for all. Empty for a kind that can be everyone (a level).
     */
    default List<Long> membersOf(Collection<String> keys, int most) {
        return List.of();
    }
}
