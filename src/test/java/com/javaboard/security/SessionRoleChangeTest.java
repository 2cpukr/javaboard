package com.javaboard.security;

import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.member.SessionAccount;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** A session signed in under an administrator role that has changed since ends ({@link SessionAccountGuard#roleChanged}). */
class SessionRoleChangeTest {

    private static DatabaseUserPrincipal admin(AdminRole role) {
        return new DatabaseUserPrincipal(1L, 7L, "role-admin", "hash", true, List.of(new SimpleGrantedAuthority(role.authority())));
    }

    private static DatabaseUserPrincipal member() {
        return new DatabaseUserPrincipal(1L, null, "role-admin", "hash", true, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    private static SessionAccount now(AdminRole role) {
        return new SessionAccount("hash", role == null ? null : 7L, 2, "role-admin", null, false, false, role);
    }

    @Test
    void anAdminSessionEndsWhenItsRoleChanged() {
        assertThat(SessionAccountGuard.roleChanged(admin(AdminRole.ADMIN), now(AdminRole.ADMIN))).isFalse();
        assertThat(SessionAccountGuard.roleChanged(admin(AdminRole.SUPER_ADMIN), now(AdminRole.SUPER_ADMIN))).isFalse();
        assertThat(SessionAccountGuard.roleChanged(admin(AdminRole.SUPER_ADMIN), now(AdminRole.ADMIN))).isTrue();
        assertThat(SessionAccountGuard.roleChanged(admin(AdminRole.ADMIN), now(AdminRole.SUPER_ADMIN))).isTrue();
        // Inactive or no role read: the administrator check refuses it, the session itself stays.
        assertThat(SessionAccountGuard.roleChanged(admin(AdminRole.ADMIN), now(null))).isFalse();
    }

    @Test
    void aMemberSessionEndsOnceTheAccountIsAnAdministratorOnly() {
        assertThat(SessionAccountGuard.roleChanged(member(), now(AdminRole.ADMIN))).isFalse();
        assertThat(SessionAccountGuard.roleChanged(member(), now(null))).isFalse();
        assertThat(SessionAccountGuard.roleChanged(member(), now(AdminRole.SUPER_ADMIN))).isTrue();
    }
}
