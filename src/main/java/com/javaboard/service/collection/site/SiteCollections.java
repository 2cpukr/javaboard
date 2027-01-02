package com.javaboard.service.collection.site;

import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.SiteCollectionManagerRepository;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.service.collection.SiteCollectionSwitch;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The site's one 모음 for whoever looks at it; not there while the site has it off. */
@Service
public class SiteCollections {

    private final SiteCollectionRepository collections;
    private final SiteCollectionManagerRepository managers;
    private final SiteCollectionSwitch siteSwitch;
    private final SiteCollectionStaff staff;

    public SiteCollections(SiteCollectionRepository collections, SiteCollectionManagerRepository managers,
                           SiteCollectionSwitch siteSwitch, SiteCollectionStaff staff) {
        this.collections = collections;
        this.managers = managers;
        this.siteSwitch = siteSwitch;
        this.staff = staff;
    }

    /** Whoever asks, open or not. */
    @Transactional(readOnly = true)
    public SiteCollection get() {
        return collections.find().orElseThrow(SiteCollections::missing);
    }

    /** 404 while the site has it off, and while it is closed except to who changes it. */
    @Transactional(readOnly = true)
    public SiteCollection shown(Authentication authentication, Long viewerId) {
        if (!siteSwitch.enabled()) {
            throw missing();
        }
        return collections.find().filter(site -> site.getCollection().isOpen() || changes(authentication, viewerId))
                .orElseThrow(SiteCollections::missing);
    }

    /** Whether the viewer looks after it: one of its managers, or an administrator who changes it. */
    public boolean changes(Authentication authentication, Long viewerId) {
        return viewerId != null && managers.existsByUserId(viewerId) || staff.manages(authentication);
    }

    public static BusinessException missing() {
        return new BusinessException(HttpStatus.NOT_FOUND, "모음을 찾을 수 없습니다.");
    }
}
