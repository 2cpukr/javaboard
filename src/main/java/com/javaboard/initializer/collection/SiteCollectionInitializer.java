package com.javaboard.initializer.collection;

import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.repository.collection.PostCollectionRepository;
import com.javaboard.repository.collection.SiteCollectionRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Makes the site's one 모음, closed and empty, where there is none (V225 makes it on a database with migrations). */
@Component
public class SiteCollectionInitializer implements ApplicationRunner {

    private final SiteCollectionRepository sites;
    private final PostCollectionRepository collections;

    public SiteCollectionInitializer(SiteCollectionRepository sites, PostCollectionRepository collections) {
        this.sites = sites;
        this.collections = collections;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (sites.count() == 0) {
            sites.save(new SiteCollection(collections.save(PostCollection.ofSite())));
        }
    }
}
