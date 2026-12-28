package com.javaboard.service.notification;

import com.javaboard.domain.notification.Notification;
import com.javaboard.domain.notification.NotificationChannelSetting;
import com.javaboard.domain.notification.NotificationGroupOff;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.util.List;

/** A purged member's notifications and choices go; notifications they caused for others stay without their name. */
@Component
public class NotificationMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;

    public NotificationMemberCleaner(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(Notification.class, NotificationChannelSetting.class, NotificationGroupOff.class);
    }

    @Override
    public void clean(Long userId) {
        MemberDataCleaner.execute(entityManager, userId, "delete from Notification n where n.userId = :id");
        MemberDataCleaner.execute(entityManager, userId, "update Notification n set n.actorId = null where n.actorId = :id");
        MemberDataCleaner.execute(entityManager, userId, "delete from NotificationChannelSetting s where s.id.userId = :id");
        MemberDataCleaner.execute(entityManager, userId, "delete from NotificationGroupOff o where o.userId = :id");
    }
}
