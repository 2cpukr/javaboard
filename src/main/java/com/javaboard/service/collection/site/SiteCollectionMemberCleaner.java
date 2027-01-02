package com.javaboard.service.collection.site;

import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.domain.collection.SiteCollectionManager;
import com.javaboard.domain.collection.SiteCollectionTakedown;
import com.javaboard.repository.collection.PostCollectionItemRepository;
import com.javaboard.repository.collection.SiteCollectionManagerRepository;
import com.javaboard.service.member.MemberDataCleaner;
import org.springframework.stereotype.Component;

import java.util.List;

/** A purged member is no 모음 관리자 any more, nor named as who put a post in; the 모음 and its posts stay. */
@Component
class SiteCollectionMemberCleaner implements MemberDataCleaner {

    private final SiteCollectionManagerRepository managers;
    private final PostCollectionItemRepository items;

    SiteCollectionMemberCleaner(SiteCollectionManagerRepository managers, PostCollectionItemRepository items) {
        this.managers = managers;
        this.items = items;
    }

    @Override
    public List<Class<?>> entities() {
        return List.of(SiteCollection.class, SiteCollectionManager.class, SiteCollectionTakedown.class);
    }

    @Override
    public void clean(Long userId) {
        items.forgetAdder(userId);
        managers.removeUser(userId);
    }
}
