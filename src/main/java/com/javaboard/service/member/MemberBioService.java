package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberBio;
import com.javaboard.dto.common.LinkedText;
import com.javaboard.dto.editor.EditorFormView;
import com.javaboard.dto.member.BioForm;
import com.javaboard.dto.member.SignatureForm;
import com.javaboard.repository.member.MemberBioRepository;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Members' own profile text (마이페이지 > 자기소개) and signature (서명). The profile is saved with the "공개" box and
 * shown only in the "프로필 보기" popup of their name; the signature is shown under each of their posts. The
 * profile's {@code user_profiles.bio_shown} mirrors "public and not empty" and is read with the author's
 * name ({@link MemberDisplayNames.Author#profile()}), so pages read the text only for members who show one; the same
 * for the signature ({@code signature_shown}). Neither is used while an administrator has not switched it on
 * ({@link MemberBioSwitch}).
 */
@Service
public class MemberBioService {

    /** A member's profile text and signature for the admin member dialog ("" when none). */
    public record AdminTexts(String bio, String signature) {
    }

    /** A member's profile for the popup: empty {@code parts} when they show none; {@code html} of one written in the web
     * editor (made by the site), else {@code null}. */
    public record BioView(String nickname, List<LinkedText.Part> parts, String html) {
    }

    private final MemberBioRepository bios;
    private final UserProfileRepository profiles;
    private final MemberLookup members;
    private final MemberDisplayNames names;
    private final AuditRecorder auditRecorder;
    private final MemberBioSwitch bioSwitch;
    private final BioDocuments documents;

    public MemberBioService(MemberBioRepository bios, UserProfileRepository profiles, MemberLookup members,
                            MemberDisplayNames names, AuditRecorder auditRecorder, MemberBioSwitch bioSwitch,
                            BioDocuments documents) {
        this.documents = documents;
        this.bioSwitch = bioSwitch;
        this.bios = bios;
        this.profiles = profiles;
        this.members = members;
        this.names = names;
        this.auditRecorder = auditRecorder;
    }

    /** Whether an administrator switched profiles on. */
    public boolean enabled() {
        return bioSwitch.enabled();
    }

    /** The member's own profile as the form shows it (empty and private when never written). */
    @Transactional(readOnly = true)
    public BioForm form(Long userId) {
        return bios.findById(userId).map(bio -> new BioForm(bio.getContent(), bio.getContentDoc(), bio.isOpen()))
                .orElseGet(BioForm::new);
    }

    /** The web editor the form offers beside its plain text box, starting from what the form holds. */
    @Transactional(readOnly = true)
    public EditorFormView editor(BioForm form) {
        return documents.editor(form);
    }

    /** Saves the member's profile (form already checked; a document is checked here, 409 on {@code content}) and whether others see it; audited as MEMBER_BIO_UPDATE. */
    @Transactional
    public void save(Long userId, BioForm form) {
        if (!bioSwitch.enabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "자기소개를 사용하지 않습니다.");
        }
        var user = members.requireActive(userId);
        var bio = bios.findById(userId).orElseGet(() -> new MemberBio(userId));
        if (form.isRich()) {
            var written = documents.check(form.getContentDoc());
            bio.change(written.text(), written.text().isEmpty() ? null : written.doc(), form.isOpen());
        } else {
            bio.change(form.getContent(), null, form.isOpen());
        }
        bios.save(bio);
        profiles.markBioShown(userId, bio.shown());
        auditRecorder.recordMemberAction(AuditAction.MEMBER_BIO_UPDATE, user);
    }

    /** {@link #save} for the app, which writes plain text only: while the words stay as they are, so does their formatting. */
    @Transactional
    public void saveWords(Long userId, BioForm form) {
        var same = bios.findById(userId).filter(bio -> bio.getContent().strip().equals(form.getContent()));
        form.setContentDoc(same.map(MemberBio::getContentDoc).orElse(null));
        save(userId, form);
    }

    /** The member's profile text (with the addresses behind its links) and signature as an administrator sees them (empty when none). */
    @Transactional(readOnly = true)
    public AdminTexts adminTexts(Long userId) {
        return bios.findById(userId).map(bio -> new AdminTexts(shownToAdmin(bio), blankToEmpty(bio.getSignature())))
                .orElseGet(() -> new AdminTexts("", ""));
    }

    /**
     * An administrator's edit of the member's profile text and signature (removing unsuitable parts; lengths already
     * checked), whether or not those features are switched on and without auditing (the caller does). {@code null}
     * keeps a text; a changed profile becomes plain text; the public/private choice stays. Returns the names of what changed ({@code bio}, {@code signature}).
     */
    @Transactional
    public List<String> editByAdmin(Long userId, String content, String signature) {
        var bio = bios.findById(userId).orElseGet(() -> new MemberBio(userId));
        var changed = new java.util.ArrayList<String>();
        if (content != null && !content.strip().equals(shownToAdmin(bio).strip())) {
            bio.change(content, null, bio.isOpen());
            changed.add("bio");
        }
        if (signature != null && !signature.strip().equals(blankToEmpty(bio.getSignature()).strip())) {
            bio.changeSignature(signature);
            changed.add("signature");
        }
        if (!changed.isEmpty()) {
            bios.save(bio);
            profiles.markBioShown(userId, bio.shown());
            profiles.markSignatureShown(userId, bio.signatureShown());
        }
        return changed;
    }

    private String shownToAdmin(MemberBio bio) {
        return blankToEmpty(documents.words(bio.getContent(), bio.getContentDoc()));
    }

    private static String blankToEmpty(String text) {
        return text == null || text.isBlank() ? "" : text;
    }

    /** Whether an administrator switched signatures on. */
    public boolean signaturesEnabled() {
        return bioSwitch.signaturesEnabled();
    }

    /** The member's own signature as the form shows it (empty when never written). */
    @Transactional(readOnly = true)
    public SignatureForm signatureForm(Long userId) {
        return new SignatureForm(bios.findSignature(userId).orElse(""));
    }

    /** Saves the member's signature (form already checked); audited as MEMBER_BIO_UPDATE. */
    @Transactional
    public void saveSignature(Long userId, SignatureForm form) {
        if (!bioSwitch.signaturesEnabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "서명을 사용하지 않습니다.");
        }
        var user = members.requireActive(userId);
        var bio = bios.findById(userId).orElseGet(() -> new MemberBio(userId));
        bio.changeSignature(form.getSignature());
        bios.save(bio);
        profiles.markSignatureShown(userId, bio.signatureShown());
        auditRecorder.recordMemberAction(AuditAction.MEMBER_BIO_UPDATE, user);
    }

    /** The signature shown under a post by this author: read only when the author has one to show. */
    @Transactional(readOnly = true)
    public List<LinkedText.Part> signatureUnder(MemberDisplayNames.Author author, Long userId) {
        if (!author.showsSignature() || userId == null) {
            return null;
        }
        return bios.findSignature(userId).filter(text -> !text.isBlank()).map(LinkedText::of).orElse(null);
    }

    /** The profile of the member with this public id for the popup; nothing for an unknown or withdrawn member or
     * while profiles are off. */
    @Transactional(readOnly = true)
    public Optional<BioView> byPublicId(String publicId) {
        if (!bioSwitch.enabled()) {
            return Optional.empty();
        }
        return names.byPublicId(publicId).map(named -> bios.findPublicContent(named.id())
                .filter(content -> !content.text().isBlank())
                .map(content -> new BioView(named.nickname(), LinkedText.of(content.text()), documents.html(content.doc())))
                .orElseGet(() -> new BioView(named.nickname(), List.of(), null)));
    }
}
