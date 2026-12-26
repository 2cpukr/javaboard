package com.javaboard.security.menu;

import com.javaboard.domain.security.AclPermission;
import com.javaboard.domain.security.AclPolicy;
import com.javaboard.domain.security.AclSubjectType;
import com.javaboard.domain.security.AdminRole;
import com.javaboard.repository.security.AclPolicyRepository;
import com.javaboard.repository.security.AdminUserRepository;
import com.javaboard.security.CheckedAccount;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.RequestMemo;
import com.javaboard.security.acl.AclDecision;
import com.javaboard.security.acl.AclSubject;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What an administrator may do on an admin menu: super administrators everything, every administrator the menus
 * open to all (the dashboard), nobody else the menus only for super administrators (but administrators who give menu
 * permissions may look at {@link AdminMenu#openToGranters()}), and otherwise what the
 * {@code ADMIN_MENU} rules about them allow (resource key = menu
 * key, subject {@code ADMIN} + {@code admin_users.id}). Each request checks only its own permission: the MANAGE
 * level is stored as READ and MANAGE rules, so a DENY rule on either one is honored. Members may do nothing here.
 * <p>
 * An administrator's rules are read in one query per request ({@link RequestMemo}) and shared by the request check
 * and every sidebar item.
 */
@Component
public class AdminMenuAccess {

    /** The {@code acl_policies.resource_type} of admin menu rules. */
    public static final String RESOURCE_TYPE = "ADMIN_MENU";

    private final AclPolicyRepository rules;
    private final AdminMenuRegistry menus;
    private final AdminUserRepository admins;

    public AdminMenuAccess(AclPolicyRepository rules, AdminMenuRegistry menus, AdminUserRepository admins) {
        this.rules = rules;
        this.menus = menus;
        this.admins = admins;
    }

    /** Fails for a menu key no controller declares, so a typo shows up instead of quietly denying. */
    public boolean can(Authentication authentication, String menu, AclPermission permission) {
        menus.require(menu);
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof DatabaseUserPrincipal principal)
                || principal.getAdminUserId() == null) {
            return false;
        }
        if (isSuperAdmin(authentication) || menus.openToEveryAdmin(menu)) {
            return true;
        }
        if (menus.superAdminOnly(menu)) {
            return permission == AclPermission.READ && menus.openToGranters(menu) && grantsMenus(principal);
        }
        return rulesAllow(principal.getAdminUserId(), menu, permission);
    }

    /** As this request's session check read it; asked for only without one. */
    private boolean grantsMenus(DatabaseUserPrincipal principal) {
        return CheckedAccount.of(principal.getUserId()).map(CheckedAccount::menuGranter)
                .orElseGet(() -> admins.existsByIdAndMenuGranterTrueAndIsActiveTrue(principal.getAdminUserId()));
    }

    private boolean rulesAllow(Long adminUserId, String menu, AclPermission permission) {
        var rulesOnMenu = rulesOf(adminUserId).getOrDefault(menu, List.of()).stream()
                .filter(rule -> rule.getAction() == permission).toList();
        return AclDecision.allows(rulesOnMenu, Set.of(AclSubject.admin(adminUserId)));
    }

    /** For templates: whether the signed-in administrator may open the menu (hides the menus they may not). */
    public boolean canRead(String menu) {
        return can(SecurityContextHolder.getContext().getAuthentication(), menu, AclPermission.READ);
    }

    /** For templates: whether the signed-in administrator may change things on the menu (shows its change buttons). */
    public boolean canManage(String menu) {
        return can(SecurityContextHolder.getContext().getAuthentication(), menu, AclPermission.MANAGE);
    }

    /** What the signed-in administrator has on the menu, as requests are checked (DENY rules included). */
    public AdminMenuLevel ownLevel(String menu) {
        return AdminMenuLevel.of(AdminMenuLevel.MANAGE.permissions().stream()
                .filter(permission -> can(SecurityContextHolder.getContext().getAuthentication(), menu, permission)).toList());
    }

    /** Refuses (403) unless the signed-in administrator has the permission on the menu. */
    public void require(String menu, AclPermission permission) {
        if (!can(SecurityContextHolder.getContext().getAuthentication(), menu, permission)) {
            throw new AccessDeniedException("No " + permission + " permission on admin menu " + menu);
        }
    }

    public static boolean isSuperAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> AdminRole.SUPER_ADMIN.authority().equals(authority.getAuthority()));
    }

    /** The administrator's menu rules by menu key, read once per request. */
    private Map<String, List<AclPolicy>> rulesOf(Long adminUserId) {
        return RequestMemo.get(AdminMenuAccess.class.getName() + ".rules." + adminUserId, () -> rules
                .findByResourceTypeAndSubjectTypeAndSubjectKey(RESOURCE_TYPE, AclSubjectType.ADMIN, String.valueOf(adminUserId))
                .stream().collect(Collectors.groupingBy(AclPolicy::getResourceKey)));
    }
}
