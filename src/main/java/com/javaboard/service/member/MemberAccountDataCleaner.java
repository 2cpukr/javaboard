package com.javaboard.service.member;

import com.javaboard.domain.member.EmailVerification;
import com.javaboard.domain.member.MemberBio;
import com.javaboard.domain.member.UserConsent;
import com.javaboard.domain.member.UserOAuthAccount;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.member.UserGroupMember;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** Deletes what belongs only to the account: profile, profile text, group memberships, email verifications, consents, OAuth links. */
@Component
public class MemberAccountDataCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public MemberAccountDataCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(UserGroupMember.class, UserProfile.class, EmailVerification.class, UserConsent.class,
                UserOAuthAccount.class, MemberBio.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId,
                "delete from UserGroupMember m where m.user.id = :id",
                "delete from UserProfile p where p.userId = :id",
                "delete from EmailVerification e where e.user.id = :id",
                "delete from UserConsent c where c.user.id = :id",
                "delete from UserOAuthAccount o where o.user.id = :id",
                "delete from MemberBio b where b.userId = :id");
    }
}
