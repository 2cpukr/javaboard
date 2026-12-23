package com.javaboard.service.collection.site;

import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.domain.collection.SiteCollectionTakedown;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.service.member.MemberDataCleaner;
import org.springframework.stereotype.Component;

import java.util.List;

/** A purged member looks after no site collection; the collection stays. */
@Component
class SiteCollectionMemberCleaner implements MemberDataCleaner {

    private final SiteCollectionRepository collections;

    SiteCollectionMemberCleaner(SiteCollectionRepository collections) {
        this.collections = collections;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(SiteCollection.class, SiteCollectionTakedown.class);
    }

    @Override
    public void clean(Long userId) {
        collections.releaseManager(userId);
    }
}
