package com.javaboard.service.collection.site;

import com.javaboard.domain.collection.CollectionKey;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.service.collection.SiteCollectionSwitch;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/** Finds the site's collections (사이트 모음) for whoever looks at them; none while the site has them off. */
@Service
public class SiteCollections {

    private final SiteCollectionRepository collections;
    private final SiteCollectionSwitch siteSwitch;
    private final SiteCollectionStaff staff;

    public SiteCollections(SiteCollectionRepository collections, SiteCollectionSwitch siteSwitch, SiteCollectionStaff staff) {
        this.collections = collections;
        this.siteSwitch = siteSwitch;
        this.staff = staff;
    }

    /** The open ones in their order (the tabs above them). */
    @Transactional(readOnly = true)
    public List<SiteCollection> open() {
        return siteSwitch.enabled() ? collections.findInOrder().stream().filter(site -> site.getCollection().isOpen()).toList()
                : List.of();
    }

    /** The one at this address: 404 while the site has none, and for a closed one except to who changes it. */
    @Transactional(readOnly = true)
    public SiteCollection shown(String key, Authentication authentication, Long viewerId) {
        return Optional.ofNullable(key).filter(address -> siteSwitch.enabled()).filter(CollectionKey::wellFormed)
                .flatMap(collections::findByKey)
                .filter(site -> site.getCollection().isOpen() || changes(site, authentication, viewerId))
                .orElseThrow(SiteCollections::missing);
    }

    /** Whether the viewer looks after it: its manager, or an administrator who changes every one. */
    public boolean changes(SiteCollection site, Authentication authentication, Long viewerId) {
        return site.isManagedBy(viewerId) || staff.manages(authentication);
    }

    public static BusinessException missing() {
        return new BusinessException(HttpStatus.NOT_FOUND, "사이트 모음을 찾을 수 없습니다.");
    }
}
