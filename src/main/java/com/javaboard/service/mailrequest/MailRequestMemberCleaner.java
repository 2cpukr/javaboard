package com.javaboard.service.mailrequest;

import com.javaboard.domain.maillog.MailRequest;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** The mail request records stay after a member is purged, without the member. */
@Component
public class MailRequestMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public MailRequestMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(MailRequest.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "update MailRequest r set r.userId = null where r.userId = :id");
    }
}
