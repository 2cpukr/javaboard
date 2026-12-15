package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.MemberBio;
import com.javaboard.dto.common.LinkedText;
import com.javaboard.dto.member.BioForm;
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
 * Members' own profile text (마이페이지 > 프로필): saved with the "프로필 공개" box, shown under their posts and in the
 * "프로필 보기" popup. {@code user_profiles.bio_shown} mirrors "public and not empty" and is read with the author's
 * name ({@link MemberDisplayNames.Author#profile()}), so pages read the text only for members who show one. Nothing
 * of this is used while an administrator has not switched profiles on ({@link MemberBioSwitch}).
 */
@Service
public class MemberBioService {

    /** A member's profile for the popup: empty {@code parts} when they show none. */
    public record BioView(String nickname, List<LinkedText.Part> parts) {
    }

    private final MemberBioRepository bios;
    private final UserProfileRepository profiles;
    private final MemberLookup members;
    private final MemberDisplayNames names;
    private final AuditRecorder auditRecorder;
    private final MemberBioSwitch bioSwitch;

    public MemberBioService(MemberBioRepository bios, UserProfileRepository profiles, MemberLookup members,
                            MemberDisplayNames names, AuditRecorder auditRecorder, MemberBioSwitch bioSwitch) {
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
        return bios.findById(userId).map(bio -> new BioForm(bio.getContent(), bio.isOpen())).orElseGet(BioForm::new);
    }

    /** Saves the member's profile (form already checked) and whether others see it; audited as MEMBER_BIO_UPDATE. */
    @Transactional
    public void save(Long userId, BioForm form) {
        if (!bioSwitch.enabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "프로필을 사용하지 않습니다.");
        }
        var user = members.requireActive(userId);
        var bio = bios.findById(userId).orElseGet(() -> new MemberBio(userId));
        bio.change(form.getContent(), form.isOpen());
        bios.save(bio);
        profiles.markBioShown(userId, bio.shown());
        auditRecorder.recordMemberAction(AuditAction.MEMBER_BIO_UPDATE, user);
    }

    /** The profile shown under a post by this author: read only when the author has one to show. */
    @Transactional(readOnly = true)
    public List<LinkedText.Part> under(MemberDisplayNames.Author author, Long userId) {
        if (!author.showsProfile() || userId == null) {
            return null;
        }
        var parts = text(userId);
        return parts.isEmpty() ? null : parts;
    }

    /** The profile of the member with this public id for the popup; nothing for an unknown or withdrawn member or
     * while profiles are off. */
    @Transactional(readOnly = true)
    public Optional<BioView> byPublicId(String publicId) {
        if (!bioSwitch.enabled()) {
            return Optional.empty();
        }
        return names.byPublicId(publicId).map(named -> new BioView(named.nickname(), text(named.id())));
    }

    private List<LinkedText.Part> text(Long userId) {
        return bios.findPublicContent(userId).filter(content -> !content.isBlank()).map(LinkedText::of)
                .orElseGet(List::of);
    }
}
