package com.javaboard.security;

import com.javaboard.repository.member.SessionAccount;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.io.Serial;
import java.util.Collection;
import java.util.List;

public final class DatabaseUserPrincipal extends User {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long userId;
    private final Long adminUserId;
    /** An administrator account that is also a member ({@code AdminRole.alsoMember}). */
    private final boolean memberToo;

    /**
     * An ACTIVE member (not an administrator) as a request already read it in one query ({@link SessionAccount}),
     * with the authorities {@link DatabaseUserDetailsService} gives members.
     */
    public static DatabaseUserPrincipal activeMember(Long userId, SessionAccount account) {
        if (account.activeAdminUserId() != null) {
            throw new IllegalArgumentException("An administrator is not a member principal");
        }
        return new DatabaseUserPrincipal(userId, null, account.username(), account.passwordHash(), true,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    DatabaseUserPrincipal(Long userId, Long adminUserId, String username, String passwordHash, boolean enabled,
                          Collection<? extends GrantedAuthority> authorities) {
        this(userId, adminUserId, false, username, passwordHash, enabled, authorities);
    }

    DatabaseUserPrincipal(Long userId, Long adminUserId, boolean memberToo, String username, String passwordHash,
                          boolean enabled, Collection<? extends GrantedAuthority> authorities) {
        super(username, passwordHash, enabled, true, true, true, authorities);
        this.userId = userId;
        this.adminUserId = adminUserId;
        this.memberToo = memberToo && adminUserId != null;
    }

    /**
     * This account as it signs in on the member side ({@code /login}, SNS, the app): an administrator that is also a
     * member becomes a plain member principal (no admin row, member authority only); any other account is unchanged
     * (a super administrator stays an administrator and is refused there).
     */
    public DatabaseUserPrincipal forMemberSide() {
        if (!memberToo) {
            return this;
        }
        return new DatabaseUserPrincipal(userId, null, false, getUsername(), getPassword() == null ? "" : getPassword(),
                isEnabled(), List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    public boolean isMemberToo() {
        return memberToo;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getAdminUserId() {
        return adminUserId;
    }
}
