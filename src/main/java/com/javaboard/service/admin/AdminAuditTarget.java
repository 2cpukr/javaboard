package com.javaboard.service.admin;

import com.javaboard.domain.member.UserProfile;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.service.audit.AuditTargetName;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** The administrator whose account was changed, by nickname on the audit log screen. */
@Component
class AdminAuditTarget implements AuditTargetName {

    private final AdminUserRepository admins;
    private final AdminProfiles profiles;

    AdminAuditTarget(AdminUserRepository admins, AdminProfiles profiles) {
        this.admins = admins;
        this.profiles = profiles;
    }

    @Override
    public String type() {
        return "ADMIN_USER";
    }

    @Override
    public Optional<String> name(String targetId) {
        return AuditTargetName.number(targetId).flatMap(admins::findById)
                .flatMap(admin -> profiles.of(admin.getUser())).map(UserProfile::getNickname);
    }
}
