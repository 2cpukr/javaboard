package com.javaboard.service.collection.site;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.collection.CollectionStyle;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.dto.collection.SiteCollectionDressForm;
import com.javaboard.dto.collection.SiteCollectionNameForm;
import com.javaboard.dto.common.ShownValues;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.SiteCollectionRepository;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.collection.CollectionChanger;
import com.javaboard.service.collection.CollectionEditor;
import com.javaboard.service.member.MemberLookup;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * Who changes a site collection: its manager, a member signed in to the site, only their own (마이페이지 "사이트 모음"), and a super
 * administrator every one, in the admin area; for anyone else it is not there (404). Changes of one are made one at a
 * time and audited in the same transaction: a manager's in the member log ({@link AuditAction#SITE_COLLECTION_MANAGE}), a
 * administrator's in the admin log ({@link AuditAction#SITE_COLLECTION_UPDATE}).
 */
@Service
public class SiteCollectionDesk {

    private final SiteCollectionRepository collections;
    private final SiteCollectionStaff staff;
    private final MemberLookup members;
    private final CollectionEditor editor;
    private final AuditRecorder audit;

    public SiteCollectionDesk(SiteCollectionRepository collections, SiteCollectionStaff staff, MemberLookup members,
                              CollectionEditor editor, AuditRecorder audit) {
        this.collections = collections;
        this.staff = staff;
        this.members = members;
        this.editor = editor;
        this.audit = audit;
    }

    /** The one the signed-in member manages; none for an administrator signed in to the admin area. */
    @Transactional(readOnly = true)
    public Optional<SiteCollection> mine() {
        return memberId().flatMap(collections::findByManagerId);
    }

    /** Whether the signed-in member manages one. */
    @Transactional(readOnly = true)
    public boolean managing() {
        return mine().isPresent();
    }

    @Transactional(readOnly = true)
    public SiteCollection require(Long id) {
        return collections.findWithLook(id).filter(this::allowed).orElseThrow(SiteCollections::missing);
    }

    private boolean allowed(SiteCollection site) {
        var member = memberId();
        if (member.isPresent()) {
            return site.isManagedBy(member.get());
        }
        staff.requireManager();
        return true;
    }

    private static Optional<Long> memberId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && principal.getAdminUserId() == null ? Optional.of(principal.getUserId()) : Optional.empty();
    }

    /** Locks the collection and runs the change; {@code detail} says what for the audit log. */
    @Transactional
    public void change(Long id, String detail, Consumer<SiteCollection> change) {
        var site = collections.lock(id).filter(this::allowed).orElseThrow(SiteCollections::missing);
        var member = memberId().map(members::requireActive);
        change.accept(site);
        if (member.isPresent()) {
            audit.recordMemberAction(AuditAction.SITE_COLLECTION_MANAGE, member.get(), "collection=" + id + ", " + detail);
        } else {
            audit.recordAdminAction(AuditAction.SITE_COLLECTION_UPDATE, String.valueOf(id), detail);
        }
    }

    /** Changes what a member's collection has too: its pictures and its footer. */
    public CollectionChanger of(Long id) {
        return (detail, change) -> change(id, detail, site -> change.accept(site.getCollection()));
    }

    @Transactional
    public void open(Long id, boolean open) {
        change(id, open ? "opened" : "closed", site -> site.getCollection().open(open));
    }

    /** The mark of the title and the introduction, for the page that saves only those ({@link #name}). */
    public static String nameMark(SiteCollection site) {
        return ShownValues.mark(site.getTitle(), site.getIntro());
    }

    /** The title and the introduction; not over what someone else saved meanwhile. */
    @Transactional
    public void name(Long id, SiteCollectionNameForm name) {
        change(id, "name", site -> {
            requireSame(name, nameMark(site), "제목이나 소개가");
            site.name(name.getTitle(), name.getIntro());
        });
    }

    @Transactional
    public void changeStyle(Long id, CollectionStyle style) {
        change(id, "style=" + style, site -> site.getCollection().changeStyle(style));
    }

    /** One of the site's themes, or blank to follow the site's. */
    @Transactional
    public void changeTheme(Long id, String theme) {
        var chosen = editor.checkedTheme(theme);
        change(id, "theme=" + (chosen == null ? "site" : chosen), site -> site.getCollection().useTheme(chosen));
    }

    /** The title and the introduction as they are stored, with the mark of all that {@link #dress} saves. */
    public static SiteCollectionNameForm nameForm(SiteCollection site) {
        var form = new SiteCollectionNameForm(site.getTitle(), site.getIntro());
        var collection = site.getCollection();
        form.setShown(ShownValues.mark(site.getTitle(), site.getIntro(), collection.getStyle(), collection.getTheme()));
        return form;
    }

    /** The title, the introduction, the style and the theme, saved together; not over what someone else saved meanwhile. */
    @Transactional
    public void dress(Long id, SiteCollectionDressForm form) {
        boolean keepsColors = SiteCollectionDressForm.IMPORTED.equals(form.theme());
        var theme = keepsColors ? null : editor.checkedTheme(form.theme());
        change(id, "name, style=" + form.style() + (keepsColors ? "" : ", theme=" + (theme == null ? "site" : theme)), site -> {
            requireSame(form.name(), nameForm(site).getShown(), "제목이나 스타일이");
            site.name(form.name().getTitle(), form.name().getIntro());
            site.getCollection().changeStyle(form.style());
            if (!keepsColors) {
                site.getCollection().useTheme(theme);
            }
        });
    }

    private static void requireSame(SiteCollectionNameForm sent, String now, String what) {
        if (ShownValues.changed(sent.getShown(), now)) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "그사이 다른 창에서 " + what + " 바뀌어 저장하지 않았습니다. 아래에 보이는 지금 값에서 다시 고쳐 주세요.");
        }
    }

    @Transactional
    public void changeColors(Long id, String code) {
        var colors = CollectionEditor.checkedColors(code);
        change(id, "theme=imported", site -> site.getCollection().useColors(colors));
    }
}
