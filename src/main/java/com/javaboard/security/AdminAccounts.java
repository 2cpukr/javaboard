package com.javaboard.security;

import com.javaboard.domain.security.AdminUser;
import com.javaboard.repository.security.AdminUserRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Administrator accounts as other features see them: whether a member account is (also) an administrator. Only
 * authentication and the administrator module ({@code service/admin}) use {@link AdminUserRepository} itself
 * ({@code ModuleBoundaryTest}).
 */
@Component
public class AdminAccounts {

    private final AdminUserRepository admins;

    public AdminAccounts(AdminUserRepository admins) {
        this.admins = admins;
    }

    /** The administrator account of this user account, if it is one (active or not). */
    @Transactional(readOnly = true)
    public Optional<AdminUser> of(Long userId) {
        return userId == null ? Optional.empty() : admins.findByUser_Id(userId);
    }

    /** Whether this user account is an administrator account (active or not). */
    @Transactional(readOnly = true)
    public boolean isAdmin(Long userId) {
        return of(userId).isPresent();
    }

    /** Those of these user accounts that are administrators whose account is not withdrawn. */
    @Transactional(readOnly = true)
    public List<Long> liveUserIds(Collection<Long> userIds) {
        return admins.findLiveUserIds(userIds);
    }
}
