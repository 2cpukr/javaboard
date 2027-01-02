package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.dto.member.AdminMemberProfileRequest;
import com.javaboard.dto.member.AdminMemberProfileView;
import com.javaboard.exception.BusinessException;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.icon.MemberIconService;
import com.javaboard.service.settings.TextLengthLimit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;

/**
 * Administrators editing a member's profile text and signature (removing unsuitable parts, for reported profiles) and
 * taking away their nickname icon, once or until they may have one again, in the member edit dialog. Works whether or not those features are switched on;
 * the member is not notified. Audited as MEMBER_PROFILE_EDIT with what changed, never the text.
 */
@Service
public class MemberProfileAdminService {

    private final MemberLookup members;
    private final CurrentAdmin currentAdmin;
    private final MemberBioService bios;
    private final MemberIconService icons;
    private final MemberBioLimit bioLimit;
    private final MemberSignatureLimit signatureLimit;
    private final AuditRecorder auditRecorder;

    public MemberProfileAdminService(MemberLookup members, CurrentAdmin currentAdmin, MemberBioService bios,
                                     MemberIconService icons, MemberBioLimit bioLimit,
                                     MemberSignatureLimit signatureLimit, AuditRecorder auditRecorder) {
        this.members = members;
        this.currentAdmin = currentAdmin;
        this.bios = bios;
        this.icons = icons;
        this.bioLimit = bioLimit;
        this.signatureLimit = signatureLimit;
        this.auditRecorder = auditRecorder;
    }

    @Transactional(readOnly = true)
    public AdminMemberProfileView view(Long memberId) {
        return profileOf(members.requireChangeable(memberId).getId());
    }

    @Transactional
    public AdminMemberProfileView edit(Long memberId, AdminMemberProfileRequest request) {
        currentAdmin.require();
        var userId = members.lockChangeable(memberId).getId();
        var now = bios.adminTexts(userId);
        if (!now.bio().equals(request.bio())) { // With the addresses behind its links it may be longer than a member may write.
            requireFits(bioLimit, request.bio(), "bio");
        }
        requireFits(signatureLimit, request.signature(), "signature");
        var changed = new ArrayList<>(bios.editByAdmin(userId,
                MemberEditMerge.field(request.bio(), request.bioBefore(), now.bio()),
                MemberEditMerge.field(request.signature(), request.signatureBefore(), now.signature())));
        if (request.removeIcon() && icons.clear(userId)) {
            changed.add("icon");
        }
        if (request.iconBanned() != null && icons.ban(userId, request.iconBanned())) {
            changed.add(request.iconBanned() ? "icon-banned" : "icon-allowed");
        }
        if (!changed.isEmpty()) {
            auditRecorder.recordAdminAction(AuditAction.MEMBER_PROFILE_EDIT, String.valueOf(userId),
                    "changed=" + String.join(",", changed));
        }
        return profileOf(userId);
    }

    private AdminMemberProfileView profileOf(Long userId) {
        var texts = bios.adminTexts(userId);
        return new AdminMemberProfileView(texts.bio(), texts.signature(), icons.url(userId), icons.banned(userId));
    }

    private static void requireFits(TextLengthLimit limit, String text, String field) {
        if (text != null && !limit.fits(text)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, field, limit.tooLong(TextLengthLimit.count(text)));
        }
    }
}
