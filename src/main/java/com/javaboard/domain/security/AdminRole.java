package com.javaboard.domain.security;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Values of {@code admin_users.admin_role}; every one grants access to the admin area. A Spring Security role is the
 * same name with the {@code ROLE_} prefix. {@link AdminRoles} repeats the names as constants for annotations.
 */
public enum AdminRole {
    ADMIN,
    SUPER_ADMIN;

    /** Every role that may use the admin area. */
    public static final Set<AdminRole> ALL = Set.of(values());
    /**
     * The roles whose accounts are administrators only. An ADMIN account (made by a super administrator, or a member
     * made an administrator) is also a member: it signs in at {@code /login}, the app and SNS as a member, and at
     * {@code /admin/login} as an administrator, each a separate sign-in.
     */
    public static final Set<AdminRole> ADMIN_ONLY = Set.of(SUPER_ADMIN);

    /** Whether an account with this role is also a member ({@link #ADMIN_ONLY}). */
    public boolean alsoMember() {
        return !ADMIN_ONLY.contains(this);
    }

    /** The role names, e.g. for {@code hasAnyRole}. */
    public static List<String> names() {
        return Arrays.stream(values()).map(Enum::name).toList();
    }

    /** The Spring Security authority, e.g. {@code ROLE_ADMIN}. */
    public String authority() {
        return "ROLE_" + name();
    }
}
