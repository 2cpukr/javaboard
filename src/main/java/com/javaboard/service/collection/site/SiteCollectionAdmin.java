package com.javaboard.service.collection.site;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.collection.CollectionKey;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.dto.collection.SiteCollectionAdminRow;
import com.javaboard.dto.collection.SiteCollectionCreateRequest;
import com.javaboard.dto.common.MoveDirection;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.PostCollectionItemRepository;
import com.javaboard.repository.collection.PostCollectionRepository;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.repository.collection.SiteCollectionTakedownRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.collection.CollectionImages;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/** The site's collections as super administrators keep them: made (closed), ordered, given to a manager and deleted. */
@Service
public class SiteCollectionAdmin {

    public static final String MENU = "site-collections";
    /** How many a site may have: every one is a tab above the posts. */
    static final int MAX = 30;

    private final SiteCollectionRepository collections;
    private final PostCollectionRepository looks;
    private final PostCollectionItemRepository items;
    private final SiteCollectionTakedownRepository takedowns;
    private final CollectionImages images;
    private final SiteCollectionManagers managers;
    private final SiteCollectionFirstPage firstPage;
    private final SiteSettingService settings;
    private final MemberDisplayNames names;
    private final MemberLookup members;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder audit;

    public SiteCollectionAdmin(SiteCollectionRepository collections, PostCollectionRepository looks,
                               PostCollectionItemRepository items, SiteCollectionTakedownRepository takedowns,
                               CollectionImages images, SiteCollectionManagers managers, SiteCollectionFirstPage firstPage,
                               SiteSettingService settings, MemberDisplayNames names, MemberLookup members,
                               CurrentAdmin currentAdmin, AuditRecorder audit) {
        this.collections = collections;
        this.looks = looks;
        this.items = items;
        this.takedowns = takedowns;
        this.images = images;
        this.managers = managers;
        this.firstPage = firstPage;
        this.settings = settings;
        this.names = names;
        this.members = members;
        this.currentAdmin = currentAdmin;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<SiteCollectionAdminRow> rows() {
        currentAdmin.requireSuperAdmin();
        var all = collections.findInOrder();
        var nicknames = names.of(all.stream().map(SiteCollection::getManagerId).filter(Objects::nonNull).toList());
        return all.stream().map(site -> new SiteCollectionAdminRow(site.getId(), site.getTitle(),
                site.getManagerId() == null ? null : MemberDisplayNames.nameOf(nicknames, site.getManagerId()),
                site.getManagerId() == null ? null : members.usernameOf(site.getManagerId()).orElse(null),
                items.countByCollectionId(site.getCollection().getId()), site.getCollection().isOpen(),
                firstPage.isPicked(site), site.path())).toList();
    }

    @Transactional
    public Long create(SiteCollectionCreateRequest request) {
        currentAdmin.requireSuperAdmin();
        var all = collections.lockAll();
        if (all.size() >= MAX) {
            throw new BusinessException(HttpStatus.CONFLICT, "사이트 모음은 " + MAX + "개까지 만들 수 있습니다.");
        }
        int last = all.stream().mapToInt(SiteCollection::getSortOrder).max().orElse(-1);
        var site = collections.save(new SiteCollection(looks.save(PostCollection.ofSite(CollectionKey.generate())),
                request.title(), last + 1));
        audit.recordAdminAction(AuditAction.SITE_COLLECTION_CREATE, String.valueOf(site.getId()));
        if (request.manager() != null && !request.manager().isBlank()) {
            managers.assign(site, request.manager());
        }
        return site.getId();
    }

    /** {@code username}: who looks after it from now on; blank for nobody. */
    @Transactional
    public void assign(Long id, String username) {
        currentAdmin.requireSuperAdmin();
        managers.assign(lock(id), username);
    }

    @Transactional
    public void move(Long id, MoveDirection direction) {
        currentAdmin.requireSuperAdmin();
        collections.lockAll();
        var ordered = collections.findInOrder();
        ordered.stream().filter(site -> site.getId().equals(id)).findFirst()
                .ifPresent(site -> direction.move(ordered, site, SiteCollection::changeSortOrder));
    }

    /** Deletes the collection; the posts stay on their boards, and what their authors asked for stays in force. */
    @Transactional
    public void delete(Long id) {
        currentAdmin.requireSuperAdmin();
        var site = lock(id);
        managers.assign(site, null);
        if (firstPage.isPicked(site)) {
            settings.storeValue(SiteCollectionFirstPage.KEY, SiteCollectionFirstPage.LATEST);
        }
        var look = site.getCollection();
        takedowns.leave(id);
        items.removeAll(look.getId());
        images.deleteAll(look);
        collections.delete(site);
        collections.flush();
        looks.delete(look);
        audit.recordAdminAction(AuditAction.SITE_COLLECTION_DELETE, String.valueOf(id));
    }

    private SiteCollection lock(Long id) {
        return collections.lock(id).orElseThrow(SiteCollections::missing);
    }
}
