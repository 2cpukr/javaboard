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
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.collection.CollectionImages;
import com.javaboard.service.common.IdCounts;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

/** The site's collections as whoever has the menu keeps them ({@link SiteCollectionStaff}): made (closed), ordered, given to a manager and deleted. */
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
    private final MemberRecords members;
    private final SiteCollectionStaff staff;
    private final AuditRecorder audit;

    public SiteCollectionAdmin(SiteCollectionRepository collections, PostCollectionRepository looks,
                               PostCollectionItemRepository items, SiteCollectionTakedownRepository takedowns,
                               CollectionImages images, SiteCollectionManagers managers, SiteCollectionFirstPage firstPage,
                               SiteSettingService settings, MemberDisplayNames names, MemberRecords members,
                               SiteCollectionStaff staff, AuditRecorder audit) {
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
        this.staff = staff;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<SiteCollectionAdminRow> rows() {
        staff.requireReader();
        var all = collections.findInOrder();
        var managerIds = all.stream().map(SiteCollection::getManagerId).filter(Objects::nonNull).toList();
        var nicknames = names.of(managerIds);
        var usernames = members.usernames(managerIds);
        var posts = IdCounts.of(items.countIn(all.stream().map(site -> site.getCollection().getId()).toList()));
        return all.stream().map(site -> new SiteCollectionAdminRow(site.getId(), site.getTitle(),
                site.getManagerId() == null ? null : MemberDisplayNames.nameOf(nicknames, site.getManagerId()),
                usernames.get(site.getManagerId()),
                posts.getOrDefault(site.getCollection().getId(), 0L), site.getCollection().isOpen(),
                firstPage.isPicked(site), site.path())).toList();
    }

    @Transactional
    public Long create(SiteCollectionCreateRequest request) {
        staff.requireManager();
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
        staff.requireManager();
        managers.assign(lock(id), username);
    }

    @Transactional
    public void move(Long id, MoveDirection direction) {
        staff.requireManager();
        collections.lockAll();
        var ordered = collections.findInOrder();
        ordered.stream().filter(site -> site.getId().equals(id)).findFirst()
                .ifPresent(site -> direction.move(ordered, site, SiteCollection::changeSortOrder));
    }

    /** Deletes the collection; the posts stay on their boards, and what their authors asked for stays in force. */
    @Transactional
    public void delete(Long id) {
        staff.requireManager();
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
