package com.javaboard.service.member;

import com.javaboard.domain.member.EmailVerification;
import com.javaboard.domain.member.MemberBio;
import com.javaboard.domain.member.MemberLevelBefore;
import com.javaboard.domain.member.MemberSuspension;
import com.javaboard.domain.member.UserConsent;
import com.javaboard.domain.member.UserOAuthAccount;
import com.javaboard.domain.member.UserProfile;
import com.javaboard.domain.member.UserGroupMember;
import com.javaboard.service.member.icon.MemberIconService;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Deletes what belongs only to the account: the nickname icon file, profile text, group memberships, email
 * verifications, consents, OAuth links, why they were blocked, their level before the latest bulk change. The profile row stays for the former member's nickname (shown on their posts
 * and comments, never given to anyone else) with everything else in it emptied: name, email, phone and signature.
 */
@Component
public class MemberAccountDataCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;
    private final ObjectProvider<MemberIconService> icons;

    public MemberAccountDataCleaner(EntityManager entityManager, ObjectProvider<MemberIconService> icons) {
        this.entityManager = entityManager;
        this.icons = icons;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(UserGroupMember.class, UserProfile.class, EmailVerification.class, UserConsent.class,
                UserOAuthAccount.class, MemberBio.class, MemberSuspension.class,
                MemberLevelBefore.class);
    }

    @Override
    public void clean(Long userId) {
        icons.ifAvailable(service -> service.forget(userId));
        MemberDataCleaner.execute(entityManager, userId,
                "delete from UserGroupMember m where m.user.id = :id",
                "update UserProfile p set p.oneAdsense = false, p.myBoards = null, p.myBoardsShape = null, p.name = null, p.email = null, p.emailVerified = false, p.emailVerifiedAt = null, p.emailBounce = null, p.emailBouncedAt = null, "
                        + "p.phone = null, p.bioShown = false, p.signatureShown = false, p.iconFile = null, p.iconBanned = false where p.userId = :id",
                "delete from EmailVerification e where e.user.id = :id",
                "delete from UserConsent c where c.user.id = :id",
                "delete from UserOAuthAccount o where o.user.id = :id",
                "delete from MemberBio b where b.userId = :id",
                "delete from MemberSuspension s where s.userId = :id",
                "delete from MemberLevelBefore b where b.userId = :id",
                "update User u set u.idleNoticedAt = null where u.id = :id");
    }
}
