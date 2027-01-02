package com.javaboard.service.collection;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.collection.CollectionKey;
import com.javaboard.domain.collection.CollectionStyle;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.collection.PostCollectionRepository;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.collection.theme.CollectionPalette;
import com.javaboard.service.member.MemberLookup;
import com.javaboard.service.settings.SiteTheme;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.Consumer;

/**
 * A member's changes to their own collection: opening and closing it, its style and its colours. The collection is made
 * by the first change. A member's changes are made one at a time ({@link MemberLookup#hold}) and audited in the same
 * transaction ({@link AuditAction#MEMBER_COLLECTION_UPDATE}).
 */
@Service
public class CollectionEditor {

    private final PostCollectionRepository collections;
    private final CollectionSwitch collectionSwitch;
    private final MemberLookup members;
    private final SiteTheme siteTheme;
    private final AuditRecorder audit;
    private final ApplicationEventPublisher events;

    public CollectionEditor(PostCollectionRepository collections, CollectionSwitch collectionSwitch, MemberLookup members,
                            SiteTheme siteTheme, AuditRecorder audit, ApplicationEventPublisher events) {
        this.collections = collections;
        this.collectionSwitch = collectionSwitch;
        this.members = members;
        this.siteTheme = siteTheme;
        this.audit = audit;
        this.events = events;
    }

    /** Changes the member's collection, made now when they have none; {@code detail} says what for the audit log. */
    @Transactional
    PostCollection change(Long memberId, String detail, Consumer<PostCollection> change) {
        collectionSwitch.require();
        members.hold(memberId);
        var member = members.requireActive(memberId);
        var collection = own(memberId);
        change.accept(collection);
        events.publishEvent(new OpenCollections.Changed());
        audit.recordMemberAction(AuditAction.MEMBER_COLLECTION_UPDATE, member, detail);
        return collection;
    }

    /** Changes the member's own, for what a site collection has too (pictures, the footer). */
    CollectionChanger of(Long memberId) {
        return (detail, change) -> change(memberId, detail, change);
    }

    /** The member's collection, made now when they have none: a preview needs its address. */
    @Transactional
    public PostCollection prepare(Long memberId) {
        collectionSwitch.require();
        members.hold(memberId);
        members.requireActive(memberId);
        return own(memberId);
    }

    private PostCollection own(Long memberId) {
        return collections.findByMemberId(memberId)
                .orElseGet(() -> collections.save(new PostCollection(memberId, CollectionKey.generate())));
    }

    @Transactional
    public void open(Long memberId, boolean open) {
        change(memberId, open ? "opened" : "closed", collection -> collection.open(open));
    }

    @Transactional
    public void changeStyle(Long memberId, CollectionStyle style) {
        change(memberId, "style=" + style, collection -> collection.changeStyle(style));
    }

    /** One of the site's themes, or blank to follow the site's. */
    @Transactional
    public void changeTheme(Long memberId, String theme) {
        var chosen = checkedTheme(theme);
        change(memberId, "theme=" + (chosen == null ? "site" : chosen), collection -> collection.useTheme(chosen));
    }

    /** The theme picked, {@code null} for the site's (400 for one the site does not offer). */
    public String checkedTheme(String theme) {
        var chosen = theme == null || theme.isBlank() ? null : theme;
        if (chosen != null && !siteTheme.ids().contains(chosen)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "테마를 다시 고르세요.");
        }
        return chosen;
    }

    /** An imported theme's colours as the form sent them back, put right once more ({@link CollectionPalette#readable}). */
    @Transactional
    public void changeColors(Long memberId, String code) {
        var colors = checkedColors(code);
        change(memberId, "theme=imported", collection -> collection.useColors(colors));
    }

    public static String checkedColors(String code) {
        return CollectionPalette.of(code).map(CollectionPalette::readable).map(CollectionPalette::code)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "테마 색을 다시 가져오세요."));
    }
}
