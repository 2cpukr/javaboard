package com.javaboard.service.message;

import com.javaboard.domain.message.Message;
import com.javaboard.domain.message.MessageBlock;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * A purged member's messages: those they received go; those they sent stay with the receivers (shown as from
 * "탈퇴한 회원") unless the receiver already removed them. Photos no message has any more go too. Their blocks, both ways, go.
 */
@Component
public class MessageMemberCleaner implements MemberDataCleaner {

    private final EntityManager entityManager;
    private final ApplicationEventPublisher events;

    public MessageMemberCleaner(EntityManager entityManager, ApplicationEventPublisher events) {
        this.events = events;
        this.entityManager = entityManager;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(Message.class, MessageBlock.class);
    }

    @Override
    public void clean(Long userId) {
        var photoGroups = entityManager.createQuery("select distinct m.photoGroupId from Message m where m.photoGroupId is not null "
                + "and (m.receiver.id = :id or (m.sender.id = :id and m.receiverDeleted = true))", Long.class)
                .setParameter("id", userId).getResultList();
        MemberDataCleaner.execute(entityManager, userId,
                "delete from Message m where m.receiver.id = :id",
                "delete from Message m where m.sender.id = :id and m.receiverDeleted = true",
                "update Message m set m.sender = null where m.sender.id = :id",
                "delete from MessageBlock b where b.id.blockerId = :id or b.id.blockedId = :id");
        events.publishEvent(new MessagePhotos.MessagesGone(photoGroups));
    }
}
