package com.javaboard.service.collection.site;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.collection.CollectionStyle;
import com.javaboard.domain.collection.SiteCollection;
import com.javaboard.dto.collection.SiteCollectionDressForm;
import com.javaboard.dto.collection.SiteCollectionNameForm;
import com.javaboard.dto.common.ShownValues;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.SiteCollectionManagerRepository;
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
 * Who changes the site's 모음: its managers, members signed in to the site (마이페이지 "모음"), all of them the same one, and
 * an administrator in the admin area; for anyone else it is not there (404). Changes are made one at a time and audited in
 * the same transaction: a manager's in the member log ({@link AuditAction#SITE_COLLECTION_MANAGE}), an administrator's in
 * the admin log ({@link AuditAction#SITE_COLLECTION_UPDATE}).
 */
@Service
public class SiteCollectionDesk {

    private final SiteCollectionRepository collections;
    private final SiteCollectionManagerRepository managers;
    private final SiteCollectionStaff staff;
    private final MemberLookup members;
    private final CollectionEditor editor;
    private final AuditRecorder audit;

    public SiteCollectionDesk(SiteCollectionRepository collections, SiteCollectionManagerRepository managers,
                              SiteCollectionStaff staff, MemberLookup members,
                              CollectionEditor editor, AuditRecorder audit) {
        this.collections = collections;
        this.managers = managers;
        this.staff = staff;
        this.members = members;
        this.editor = editor;
        this.audit = audit;
    }

    /** Whether the signed-in member is one of its managers; not an administrator signed in to the admin area. */
    @Transactional(readOnly = true)
    public boolean managing() {
        return memberId().filter(managers::existsByUserId).isPresent();
    }

    @Transactional(readOnly = true)
    public SiteCollection require() {
        requireAllowed();
        return collections.find().orElseThrow(SiteCollections::missing);
    }

    private void requireAllowed() {
        if (memberId().isEmpty()) {
            staff.requireManager();
        } else if (!managing()) {
            throw SiteCollections.missing();
        }
    }

    /** The member signed in to the site; none for an administrator signed in to the admin area. */
    static Optional<Long> memberId() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof DatabaseUserPrincipal principal
                && principal.getAdminUserId() == null ? Optional.of(principal.getUserId()) : Optional.empty();
    }

    /** Locks it and runs the change; {@code detail} says what for the audit log. */
    @Transactional
    public void change(String detail, Consumer<SiteCollection> change) {
        requireAllowed();
        var site = collections.lock().orElseThrow(SiteCollections::missing);
        var member = memberId().map(members::requireActive);
        change.accept(site);
        if (member.isPresent()) {
            audit.recordMemberAction(AuditAction.SITE_COLLECTION_MANAGE, member.get(), detail);
        } else {
            audit.recordAdminAction(AuditAction.SITE_COLLECTION_UPDATE, String.valueOf(site.getId()), detail);
        }
    }

    /** Changes what a member's collection has too: its pictures and its footer. */
    public CollectionChanger of() {
        return (detail, change) -> change(detail, site -> change.accept(site.getCollection()));
    }

    @Transactional
    public void open(boolean open) {
        change(open ? "opened" : "closed", site -> site.getCollection().open(open));
    }

    /** The mark of the title and the introduction, for the page that saves only those ({@link #name}). */
    public static String nameMark(SiteCollection site) {
        return ShownValues.mark(site.getTitle(), site.getIntro());
    }

    /** The title and the introduction; not over what someone else saved meanwhile. */
    @Transactional
    public void name(SiteCollectionNameForm name) {
        change("name", site -> {
            requireSame(name, nameMark(site), "제목이나 소개가");
            site.name(name.getTitle(), name.getIntro());
        });
    }

    @Transactional
    public void changeStyle(CollectionStyle style) {
        change("style=" + style, site -> site.getCollection().changeStyle(style));
    }

    /** One of the site's themes, or blank to follow the site's. */
    @Transactional
    public void changeTheme(String theme) {
        var chosen = editor.checkedTheme(theme);
        change("theme=" + (chosen == null ? "site" : chosen), site -> site.getCollection().useTheme(chosen));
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
    public void dress(SiteCollectionDressForm form) {
        boolean keepsColors = SiteCollectionDressForm.IMPORTED.equals(form.theme());
        var theme = keepsColors ? null : editor.checkedTheme(form.theme());
        change("name, style=" + form.style() + (keepsColors ? "" : ", theme=" + (theme == null ? "site" : theme)), site -> {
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
                    "그사이 다른 사람이나 다른 창에서 " + what + " 바뀌어 저장하지 않았습니다. 아래에 보이는 지금 값에서 다시 고쳐 주세요.");
        }
    }

    @Transactional
    public void changeColors(String code) {
        var colors = CollectionEditor.checkedColors(code);
        change("theme=imported", site -> site.getCollection().useColors(colors));
    }
}
