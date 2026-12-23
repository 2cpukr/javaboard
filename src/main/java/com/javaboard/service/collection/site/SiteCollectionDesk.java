package com.javaboard.service.collection.site;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.dto.collection.SiteCollectionDressForm;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.collection.CollectionChanger;
import com.javaboard.service.collection.CollectionEditor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * Who changes a site collection: its manager only their own, a super administrator every one; for anyone else it is not
 * there (404). Changes of one are made one at a time and audited in the same transaction
 * ({@link AuditAction#SITE_COLLECTION_UPDATE}).
 */
@Service
public class SiteCollectionDesk {

    /** The admin menu of the managers ("내 모음"). */
    public static final String MENU = "my-collection";

    private final SiteCollectionRepository collections;
    private final CurrentAdmin currentAdmin;
    private final CollectionEditor editor;
    private final AuditRecorder audit;

    public SiteCollectionDesk(SiteCollectionRepository collections, CurrentAdmin currentAdmin, CollectionEditor editor,
                              AuditRecorder audit) {
        this.collections = collections;
        this.currentAdmin = currentAdmin;
        this.editor = editor;
        this.audit = audit;
    }

    /** The one the signed-in administrator manages. */
    @Transactional(readOnly = true)
    public Optional<SiteCollection> mine() {
        return collections.findByManagerId(currentAdmin.require().getUser().getId());
    }

    @Transactional(readOnly = true)
    public SiteCollection require(Long id) {
        return collections.findWithLook(id).filter(this::allowed).orElseThrow(SiteCollections::missing);
    }

    private boolean allowed(SiteCollection site) {
        var admin = currentAdmin.require();
        return admin.getAdminRole() == AdminRole.SUPER_ADMIN || site.isManagedBy(admin.getUser().getId());
    }

    /** Locks the collection and runs the change; {@code detail} says what for the audit log. */
    @Transactional
    public void change(Long id, String detail, Consumer<SiteCollection> change) {
        var site = collections.lock(id).filter(this::allowed).orElseThrow(SiteCollections::missing);
        change.accept(site);
        audit.recordAdminAction(AuditAction.SITE_COLLECTION_UPDATE, String.valueOf(id), detail);
    }

    /** Changes what a member's collection has too: its pictures and its footer. */
    public CollectionChanger of(Long id) {
        return (detail, change) -> change(id, detail, site -> change.accept(site.getCollection()));
    }

    @Transactional
    public void open(Long id, boolean open) {
        change(id, open ? "opened" : "closed", site -> site.getCollection().open(open));
    }

    /** The title, the introduction, the style and the theme, saved together. */
    @Transactional
    public void dress(Long id, SiteCollectionDressForm form) {
        boolean keepsColors = SiteCollectionDressForm.IMPORTED.equals(form.theme());
        var theme = keepsColors ? null : editor.checkedTheme(form.theme());
        change(id, "name, style=" + form.style() + (keepsColors ? "" : ", theme=" + (theme == null ? "site" : theme)), site -> {
            site.name(form.name().getTitle(), form.name().getIntro());
            site.getCollection().changeStyle(form.style());
            if (!keepsColors) {
                site.getCollection().useTheme(theme);
            }
        });
    }

    @Transactional
    public void changeColors(Long id, String code) {
        var colors = CollectionEditor.checkedColors(code);
        change(id, "theme=imported", site -> site.getCollection().useColors(colors));
    }
}
