package com.javaboard.service.member;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.domain.member.User;
import com.javaboard.dto.member.MemberUpdateRequest;
import com.javaboard.dto.member.MemberView;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.security.CurrentAdmin;
import com.javaboard.service.audit.AuditRecorder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Administrators editing a member's nickname, email and password (the username never changes), with the rules of
 * the member's own page ({@link MemberAccountRules}). Audited with the names of the changed fields, never their values;
 * nothing is audited when nothing changed. An account that never had an email is saved without one. A new password also lets in a member kept out by wrong ones.
 */
@Service
public class MemberInfoAdminService {

    private final MemberLookup members;
    private final UserProfileRepository profiles;
    private final MemberAccountRules rules;
    private final MemberSignInLocks signInLocks;
    private final CurrentAdmin currentAdmin;
    private final AuditRecorder auditRecorder;
    private final MemberViews views;

    public MemberInfoAdminService(MemberLookup members, UserProfileRepository profiles, MemberAccountRules rules,
                                  MemberSignInLocks signInLocks, CurrentAdmin currentAdmin, AuditRecorder auditRecorder, MemberViews views) {
        this.members = members;
        this.profiles = profiles;
        this.rules = rules;
        this.signInLocks = signInLocks;
        this.currentAdmin = currentAdmin;
        this.auditRecorder = auditRecorder;
        this.views = views;
    }

    @Transactional
    public MemberView update(Long memberId, MemberUpdateRequest request) {
        currentAdmin.require();
        var user = members.lockChangeable(memberId);
        var changed = save(user, request);
        if (request.password() != null) {
            signInLocks.release(user);
        }
        if (!changed.isEmpty()) {
            auditRecorder.recordAdminAction(AuditAction.MEMBER_INFO_UPDATE, String.valueOf(user.getId()),
                    "changed=" + String.join(",", changed));
        }
        return views.member(user);
    }

    private Set<String> save(User user, MemberUpdateRequest request) {
        var stored = profiles.findById(user.getId());
        if (stored.isEmpty()) {
            var made = rules.createProfile(user, request.nickname(), request.email());
            var changed = new LinkedHashSet<>(Set.of("nickname"));
            changed.addAll(rules.change(user, made, made.getNickname(), made.getEmail(), request.password()));
            return changed;
        }
        var profile = stored.get();
        return rules.change(user, profile,
                MemberEditMerge.field(request.nickname(), request.nicknameBefore(), profile.getNickname()),
                MemberEditMerge.field(request.email(), request.emailBefore(), profile.getEmail()), request.password());
    }
}
