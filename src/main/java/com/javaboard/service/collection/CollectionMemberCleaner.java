package com.javaboard.service.collection;

import com.javaboard.domain.collection.CollectionVisitStat;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.PostCollectionImage;
import com.javaboard.domain.collection.PostCollectionItem;
import com.javaboard.domain.collection.PostCollectionOldAddress;
import com.javaboard.service.member.MemberDataCleaner;
import jakarta.persistence.EntityManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.List;

/** A purged member's collection goes: its list, its addresses, its footer, its visit numbers and its pictures with their files. */
@Component
class CollectionMemberCleaner implements MemberDataCleaner {

    private static final String MINE = "(select c.id from PostCollection c where c.memberId = :id)";

    private final EntityManager entityManager;
    private final ApplicationEventPublisher events;

    CollectionMemberCleaner(EntityManager entityManager, ApplicationEventPublisher events) {
        this.entityManager = entityManager;
        this.events = events;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(PostCollection.class, PostCollectionItem.class, PostCollectionImage.class,
                CollectionVisitStat.class, PostCollectionOldAddress.class);
    }

    @Override
    public void clean(Long userId) {
        events.publishEvent(new CollectionImageCleaner.MemberGone(userId));
        MemberDataCleaner.execute(entityManager, userId,
                "delete from PostCollectionImage i where i.collectionId in " + MINE,
                "delete from PostCollectionOldAddress o where o.collectionId in " + MINE,
                "delete from CollectionVisitStat s where s.collectionId in " + MINE,
                "delete from PostCollectionItem i where i.collectionId in " + MINE,
                "delete from PostCollection c where c.memberId = :id");
    }
}
